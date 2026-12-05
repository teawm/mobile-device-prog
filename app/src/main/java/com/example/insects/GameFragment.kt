package com.example.insects

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.SoundPool
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import kotlin.math.abs
import kotlin.random.Random
import com.example.insects.ui.viewmodel.GameViewModel
import com.example.insects.data.repository.GoldRepository

class GameFragment : Fragment(), SensorEventListener {

    private lateinit var textScore: TextView
    private lateinit var textTime: TextView
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button
    private lateinit var gameField: FrameLayout

    private val viewModel: GameViewModel by viewModel()
    private val goldRepository: GoldRepository by inject()
    private lateinit var prefs: SharedPreferences

    private var gameJob: Job? = null
    private var bonusJob: Job? = null
    private var goldBugJob: Job? = null

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var soundPool: SoundPool? = null
    private var bugSoundId: Int = 0

    private var currentBonusView: ImageView? = null
    private var currentGoldBugView: ImageView? = null
    private var gravityX = 0f
    private var gravityY = 0f
    private var currentGoldPriceInKopecks: Long = 0L

    private val bugImages = intArrayOf(R.drawable.bug1, R.drawable.bug2, R.drawable.bug3)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_game, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = requireContext().getSharedPreferences("game_settings", Context.MODE_PRIVATE)

        textScore = view.findViewById(R.id.textScore)
        textTime = view.findViewById(R.id.textTime)
        btnStart = view.findViewById(R.id.btnStart)
        btnStop = view.findViewById(R.id.btnStop)
        gameField = view.findViewById(R.id.gameField)

        sensorManager = requireContext().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        soundPool = SoundPool.Builder().setMaxStreams(2).build()
        bugSoundId = soundPool?.load(requireContext(), R.raw.insect_sound, 1) ?: 0

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collectLatest { state ->
                textScore.text = "Очки: ${state.score}"
                textTime.text = "Время: ${state.timeLeft}"
                if (!state.isRunning) clearField()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            goldRepository.goldRateFlow.collectLatest { snapshot ->
                currentGoldPriceInKopecks = snapshot.priceInKopecks
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.toastMessage.collectLatest { msg ->
                if (msg != null) {
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                    viewModel.clearToast()
                }
            }
        }

        btnStart.setOnClickListener { startGame() }
        btnStop.setOnClickListener {
            viewModel.stopGame(prefs.getInt("current_player_id", -1), prefs.getInt("key_difficulty", 3))
        }

        gameField.setOnClickListener {
            if (viewModel.uiState.value.isRunning) {
                viewModel.registerMiss()
                viewModel.addScore(-1)
            }
        }

        gameField.post {
            if (viewModel.uiState.value.isRunning) {
                resumeGameLoops()
                accelerometer?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
            }
        }
    }

    private fun startGame() {
        val playerId = prefs.getInt("current_player_id", -1)
        if (playerId == -1) {
            Toast.makeText(requireContext(), "Сначала зарегистрируйте игрока!", Toast.LENGTH_LONG).show()
            return
        }

        val duration = prefs.getInt("key_duration", 60)
        val speed = prefs.getInt("key_speed", 5)
        val maxBugs = prefs.getInt("key_cockroaches", 10)
        val difficulty = prefs.getInt("key_difficulty", 3)

        viewModel.startGame(playerId, duration, speed, maxBugs, difficulty)
        clearField()

        accelerometer?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gameField.post { resumeGameLoops() }
    }

    private fun resumeGameLoops() {
        val speed = prefs.getInt("key_speed", 5)
        val maxBugs = prefs.getInt("key_cockroaches", 10)
        val spawnDelay = (2000 - (speed * 150)).toLong()

        gameJob?.cancel(); bonusJob?.cancel(); goldBugJob?.cancel()

        val state = viewModel.uiState.value

        if (state.isBonusOnScreen) spawnBonus()
        if (state.isGoldBugOnScreen) spawnGoldBug()

        gameJob = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                if (viewModel.uiState.value.isRunning && gameField.childCount < maxBugs) {
                    spawnBug()
                }
                delay(spawnDelay)
            }
        }

        bonusJob = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                val currentState = viewModel.uiState.value
                if (!currentState.isRunning) { delay(1000); continue }

                val now = System.currentTimeMillis()
                val delayTime = currentState.nextBonusTime - now

                if (delayTime <= 0) {
                    spawnBonus()
                    viewModel.updateNextBonusTime(now + 15000)
                } else {
                    delay(delayTime)
                }
            }
        }

        goldBugJob = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                val currentState = viewModel.uiState.value
                if (!currentState.isRunning) { delay(1000); continue }

                val now = System.currentTimeMillis()
                val delayTime = currentState.nextGoldBugTime - now

                if (delayTime <= 0) {
                    spawnGoldBug()
                    viewModel.updateNextGoldBugTime(now + 20000)
                } else {
                    delay(delayTime)
                }
            }
        }
    }

    private fun clearField() {
        for (i in 0 until gameField.childCount) {
            val child = gameField.getChildAt(i)
            child.animate().cancel(); child.clearAnimation()
        }
        gameField.removeAllViews()
        currentBonusView = null; currentGoldBugView = null
    }

    private fun spawnBug() {
        val bugImage = ImageView(requireContext())
        bugImage.setImageResource(bugImages[Random.nextInt(bugImages.size)])
        val bugSize = 150
        bugImage.layoutParams = FrameLayout.LayoutParams(bugSize, bugSize)

        val fieldW = gameField.width.coerceAtLeast(bugSize)
        val fieldH = gameField.height.coerceAtLeast(bugSize)

        bugImage.x = Random.nextFloat() * (fieldW - bugSize)
        bugImage.y = Random.nextFloat() * (fieldH - bugSize)

        bugImage.setOnClickListener {
            if (viewModel.uiState.value.isRunning) {
                viewModel.registerHit(); viewModel.addScore(10)
                gameField.removeView(it)
            }
        }
        gameField.addView(bugImage)
        moveBug(bugImage, bugSize)
    }

    private fun moveBug(bugImage: ImageView, bugSize: Int) {
        if (bugImage.parent == null) return
        val fieldWidth = gameField.width.coerceAtLeast(bugSize)
        val fieldHeight = gameField.height.coerceAtLeast(bugSize)

        val targetX: Float; val targetY: Float; val duration: Long
        val interpolator: android.view.animation.Interpolator

        if (viewModel.uiState.value.isBonusActive) {
            targetX = (bugImage.x + gravityX * 300f).coerceIn(0f, (fieldWidth - bugSize).toFloat())
            targetY = (bugImage.y + gravityY * 300f).coerceIn(0f, (fieldHeight - bugSize).toFloat())
            duration = 100L; interpolator = LinearInterpolator()
        } else {
            targetX = Random.nextFloat() * (fieldWidth - bugSize)
            targetY = Random.nextFloat() * (fieldHeight - bugSize)
            duration = 2000L; interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        }

        val deltaX = targetX - bugImage.x; val deltaY = targetY - bugImage.y
        if (abs(deltaX) > 1f || abs(deltaY) > 1f) {
            bugImage.rotation = Math.toDegrees(Math.atan2(deltaY.toDouble(), deltaX.toDouble())).toFloat() + 90f
        }

        bugImage.animate().cancel()
        bugImage.animate().x(targetX).y(targetY).setDuration(duration).setInterpolator(interpolator)
            .withEndAction { moveBug(bugImage, bugSize) }.start()
    }

    private fun spawnBonus() {
        if (currentBonusView != null) return

        viewModel.setBonusOnScreen(true)

        val bonusImage = ImageView(requireContext())
        bonusImage.setImageResource(R.drawable.bugbonus)
        val bonusSize = 120
        bonusImage.layoutParams = FrameLayout.LayoutParams(bonusSize, bonusSize)

        val fieldW = gameField.width.coerceAtLeast(bonusSize)
        val fieldH = gameField.height.coerceAtLeast(bonusSize)
        bonusImage.x = Random.nextFloat() * (fieldW - bonusSize)
        bonusImage.y = Random.nextFloat() * (fieldH - bonusSize)

        bonusImage.animate().scaleX(1.2f).scaleY(1.2f).setDuration(500)
            .withEndAction { bonusImage.animate().scaleX(1f).scaleY(1f).setDuration(500).start() }.start()

        bonusImage.setOnClickListener {
            activateBonus(); gameField.removeView(it); currentBonusView = null
            viewModel.setBonusOnScreen(false)
        }
        gameField.addView(bonusImage); currentBonusView = bonusImage

        viewLifecycleOwner.lifecycleScope.launch {
            delay(5000)
            if (bonusImage.parent != null) {
                gameField.removeView(bonusImage)
                if (currentBonusView == bonusImage) {
                    currentBonusView = null
                    viewModel.setBonusOnScreen(false)
                }
            }
        }
    }

    private fun activateBonus() {
        viewModel.activateBonus()
        soundPool?.play(bugSoundId, 1f, 1f, 1, 0, 1f)
        Toast.makeText(requireContext(), "🪲 Бонус! Жуки реагируют на наклон!", Toast.LENGTH_SHORT).show()
        applyGravityToAllBugs()
    }

    private fun applyGravityToAllBugs() {
        for (i in 0 until gameField.childCount) {
            val child = gameField.getChildAt(i)
            if (child is ImageView && child != currentBonusView && child != currentGoldBugView) {
                child.animate().cancel(); moveBug(child, child.width)
            }
        }
    }

    private fun spawnGoldBug() {
        if (currentGoldBugView != null) return

        viewModel.setGoldBugOnScreen(true)

        val goldBugImage = ImageView(requireContext())
        goldBugImage.setImageResource(R.drawable.buggold)
        val bugSize = 140
        goldBugImage.layoutParams = FrameLayout.LayoutParams(bugSize, bugSize)

        val fieldW = gameField.width.coerceAtLeast(bugSize)
        val fieldH = gameField.height.coerceAtLeast(bugSize)
        goldBugImage.x = Random.nextFloat() * (fieldW - bugSize)
        goldBugImage.y = Random.nextFloat() * (fieldH - bugSize)

        goldBugImage.animate().scaleX(1.15f).scaleY(1.15f).setDuration(600)
            .withEndAction { goldBugImage.animate().scaleX(1f).scaleY(1f).setDuration(600).start() }.start()

        goldBugImage.setOnClickListener {
            activateGoldBug(); gameField.removeView(it); currentGoldBugView = null
            viewModel.setGoldBugOnScreen(false)
        }
        gameField.addView(goldBugImage); currentGoldBugView = goldBugImage

        viewLifecycleOwner.lifecycleScope.launch {
            delay(7000)
            if (goldBugImage.parent != null) {
                gameField.removeView(goldBugImage)
                if (currentGoldBugView == goldBugImage) {
                    currentGoldBugView = null
                    viewModel.setGoldBugOnScreen(false)
                }
            }
        }
    }

    private fun activateGoldBug() {
        val basePoints = 50
        val priceBonus = (currentGoldPriceInKopecks / 10000).toInt()
        val totalPoints = basePoints + priceBonus
        viewModel.registerHit(); viewModel.addScore(totalPoints)
        soundPool?.play(bugSoundId, 1f, 1f, 1, 0, 1f)

        val priceText = if (currentGoldPriceInKopecks > 0) {
            val rubles = currentGoldPriceInKopecks / 100; val kopecks = currentGoldPriceInKopecks % 100
            " (курс: $rubles,${kopecks.toString().padStart(2, '0')} ₽/г)"
        } else " (курс не загружен)"
        Toast.makeText(requireContext(), "🪙 Золотой таракан! +$totalPoints очков$priceText", Toast.LENGTH_LONG).show()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
            val display = requireActivity().windowManager.defaultDisplay
            val rotation = display.rotation
            var rawX = event.values[0]; var rawY = event.values[1]
            when (rotation) {
                android.view.Surface.ROTATION_90 -> { gravityX = (rawY / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f); gravityY = (rawX / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f) }
                android.view.Surface.ROTATION_270 -> { gravityX = -(rawY / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f); gravityY = -(rawX / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f) }
                else -> { gravityX = -(rawX / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f); gravityY = (rawY / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f) }
            }
        }
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroyView() {
        super.onDestroyView()
        if (!requireActivity().isChangingConfigurations) {
            viewModel.stopGame(prefs.getInt("current_player_id", -1), prefs.getInt("key_difficulty", 3))
        }
        sensorManager?.unregisterListener(this); soundPool?.release(); soundPool = null
    }
    override fun onPause() { super.onPause(); sensorManager?.unregisterListener(this) }
    override fun onResume() {
        super.onResume()
        if (viewModel.uiState.value.isRunning) accelerometer?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }
    fun pauseGame() { if (viewModel.uiState.value.isRunning) viewModel.stopGame(prefs.getInt("current_player_id", -1), prefs.getInt("key_difficulty", 3)) }
}