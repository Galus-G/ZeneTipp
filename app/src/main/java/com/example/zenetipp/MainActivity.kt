package com.example.zenetipp

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs

data class AppStrings(
    val appTitle: String,
    val startAsHost: String,
    val joinGame: String,
    val searchingForHost: String,
    val connectToHost: (String) -> String,
    val portLabel: String,
    val yourIp: (String) -> String,
    val roundFormat: (Int) -> String,
    val categoryLabel: String,
    val playPreview: String,
    val stopPreview: String,
    val enterGuessPrompt: String,
    val reveal: String,
    val nextSong: String,
    val waitingForHost: String,
    val submittedGuess: String,
    val exactMatch: String,
    val closestMatch: String,
    val noPoints: String,
    val scoresTitle: String,
    val winnerFormat: (String, Int) -> String,
    val newGame: String,
    val playerFormat: (String, String) -> String,
    val playerTapFormat: (String, String) -> String,
    val colors: List<String>,
    val playerNameLabel: String,
    val timeWarning: (Int) -> String
)

enum class Language(val code: String, val displayName: String) {
    EN("en", "English"),
    HU("hu", "Magyar");

    val strings: AppStrings
        get() = when (this) {
            EN -> AppStrings(
                appTitle = "ZeneTipp - Music Trivia",
                startAsHost = "START AS HOST",
                joinGame = "JOIN GAME",
                searchingForHost = "Searching for Host...",
                connectToHost = { "CONNECT TO HOST ($it)" },
                portLabel = "Port",
                yourIp = { "Your IP: $it" },
                roundFormat = { "Round: $it" },
                categoryLabel = "Select Game Mode:",
                playPreview = "▶ PLAY MUSIC (30s)",
                stopPreview = "⏹ STOP MUSIC",
                enterGuessPrompt = "Guess the release year of the song:",
                reveal = "REVEAL & SCORES",
                nextSong = "NEXT SONG & ROUND",
                waitingForHost = "Waiting for Host to start next round...",
                submittedGuess = "Guess Submitted!",
                exactMatch = "EXACT YEAR! +2 Pts",
                closestMatch = "CLOSEST GUESS! +1 Pt",
                noPoints = "0 Pts",
                scoresTitle = "Leaderboard (Target: 10 Pts)",
                winnerFormat = { pName, pts -> "🎉 WINNER: $pName ($pts Points)! 🎉" },
                newGame = "START NEW GAME",
                playerFormat = { pName, bgName -> "$pName: $bgName" },
                playerTapFormat = { pName, bgName -> "$pName: $bgName (Tap to change)" },
                colors = listOf("Yellow", "Red", "Blue", "Green"),
                playerNameLabel = "Your Name:",
                timeWarning = { sec -> "⏰ ONLY $sec SECONDS LEFT! GUESS NOW!" }
            )
            HU -> AppStrings(
                appTitle = "ZeneTipp - Zenei Kvíz",
                startAsHost = "INDÍTÁS HOSTKÉNT",
                joinGame = "CSATLAKOZÁS JÁTÉKHOZ",
                searchingForHost = "Host keresése...",
                connectToHost = { "CSATLAKOZÁS A HOSTHOZ ($it)" },
                portLabel = "Port",
                yourIp = { "IP-címed: $it" },
                roundFormat = { "Kör: $it" },
                categoryLabel = "Válassz játékmódot:",
                playPreview = "▶ ZENE LEJÁTSZÁSA (30mp)",
                stopPreview = "⏹ ZENE LEÁLLÍTÁSA",
                enterGuessPrompt = "Tippeld meg a dal megjelenési évszámát:",
                reveal = "FELLEBBENTÉS ÉS PONTOK",
                nextSong = "KÖVETKEZŐ DAL ÉS KÖR",
                waitingForHost = "Várakozás a Hostra a következő körhöz...",
                submittedGuess = "Tipp elküldve!",
                exactMatch = "PONTOS TALÁLAT! +2 Pont",
                closestMatch = "LEGKÖZELEBBI TIPP! +1 Pont",
                noPoints = "0 Pont",
                scoresTitle = "Tabella (Cél: 10 Pont)",
                winnerFormat = { pName, pts -> "🎉 GYŐZTES: $pName ($pts Pont)! 🎉" },
                newGame = "ÚJ JÁTÉK INDÍTÁSA",
                playerFormat = { pName, bgName -> "$pName: $bgName" },
                playerTapFormat = { pName, bgName -> "$pName: $bgName (Koppints a váltáshoz)" },
                colors = listOf("Sárga", "Piros", "Kék", "Zöld"),
                playerNameLabel = "Játékos neved:",
                timeWarning = { sec -> "⏰ MÁR CSUPÁN $sec MÁSODPERC MARADT! TIPPELJ GYORSAN!" }
            )
        }
}

class MainActivity : ComponentActivity() {

    // Multi-Language State
    private var currentLanguage by mutableStateOf(Language.HU)

    // Player Names State
    private var myPlayerName by mutableStateOf("Player 1")
    private val playerNames = mutableStateListOf("Player 1", "Player 2", "Player 3", "Player 4")

    // Game Core State
    private var currentTurn by mutableIntStateOf(1)
    private var currentCategory by mutableStateOf(SongCategory.HUNGARIAN)
    private var currentSong by mutableStateOf(SongRepository.hungarianSongs[0])
    private val currentTitleChoices = mutableStateListOf<String>()
    private var revealed by mutableStateOf(false)
    private var gameOver by mutableStateOf(false)
    private var winnerIndex by mutableStateOf<Int?>(null)
    private val playedSongIds = mutableSetOf<String>()

    private val playerGuesses = mutableStateListOf<Int?>(null, null, null, null)
    private val playerScores = mutableStateListOf(0, 0, 0, 0)

    // Round Countdown Timer (30s)
    private var roundTimerSeconds by mutableIntStateOf(30)
    private var timerJob: Job? = null

    // MediaPlayer
    private var mediaPlayer: MediaPlayer? = null
    private var isPlayingAudio by mutableStateOf(false)

    // Network State
    private var appMode by mutableStateOf("SELECT") // SELECT, MASTER, CLIENT
    private var connectionStatus by mutableStateOf("Disconnected")
    private var ipAddress by mutableStateOf("")
    private var networkPort by mutableIntStateOf(8080)

    private val slotToIp = mutableStateListOf<String?>(null, null, null, null)
    private var myPlayerIndex by mutableIntStateOf(0)

    private var udpSocket: DatagramSocket? = null
    private var isUdpRunning = false
    private var discoveredMasterIp by mutableStateOf<String?>(null)

    // Background Color State
    private val backgroundColors = listOf(
        Color(0xFFFFEB3B), // Yellow
        Color(0xFFF44336), // Red
        Color(0xFF2196F3), // Blue
        Color(0xFF4CAF50)  // Green
    )
    private val backgroundNames = listOf("Yellow", "Red", "Blue", "Green")
    private var backgroundIndex by mutableIntStateOf(0)
    private val playerBgIndices = mutableStateListOf(0, 0, 0, 0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        networkPort = prefs.getInt("network_port", 8080)
        backgroundIndex = prefs.getInt("bg_color_index", 0)
        playerBgIndices[0] = backgroundIndex

        myPlayerName = prefs.getString("player_name", "Player 1") ?: "Player 1"
        playerNames[0] = myPlayerName

        val savedCategoryStr = prefs.getString("song_category", SongCategory.HUNGARIAN.name)
        currentCategory = try {
            SongCategory.valueOf(savedCategoryStr ?: SongCategory.HUNGARIAN.name)
        } catch (e: Exception) {
            SongCategory.HUNGARIAN
        }

        val savedLangCode = prefs.getString("language_code", "hu")
        currentLanguage = Language.entries.find { it.code == savedLangCode } ?: Language.HU

        ipAddress = getLocalIpAddress(this)

        lifecycleScope.launch {
            NetworkEventBus.events.collect { event ->
                handleNetworkEvent(event.event, event.remoteId, event.message)
            }
        }

        setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1f
                )
            ) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0F172A)) {
                        when (appMode) {
                            "SELECT" -> ModeSelectorScreen()
                            "MASTER" -> GameScreen(isMaster = true)
                            "CLIENT" -> GameScreen(isMaster = false)
                        }
                    }
                }
            }
        }
    }

    private fun savePlayerName(name: String) {
        myPlayerName = name
        playerNames[myPlayerIndex] = name
        getSharedPreferences("settings", Context.MODE_PRIVATE)
            .edit()
            .putString("player_name", name)
            .apply()
        if (appMode == "CLIENT") {
            sendNetworkMessage("CMD_PLAYER_NAME:$name")
        } else if (appMode == "MASTER") {
            broadcastState()
        }
    }

    private fun saveCategory(category: SongCategory) {
        currentCategory = category
        getSharedPreferences("settings", Context.MODE_PRIVATE)
            .edit()
            .putString("song_category", category.name)
            .apply()
        if (appMode == "CLIENT") {
            sendNetworkMessage("CMD_CATEGORY:${category.name}")
        } else if (appMode == "MASTER") {
            broadcastState()
        }
    }

    private fun startRoundTimer() {
        timerJob?.cancel()
        roundTimerSeconds = 30
        timerJob = lifecycleScope.launch {
            while (roundTimerSeconds > 0 && !revealed && !gameOver) {
                delay(1000L)
                if (!revealed && !gameOver) {
                    roundTimerSeconds--
                    if (appMode == "MASTER") {
                        broadcastState()
                    }
                }
            }
            if (roundTimerSeconds <= 0 && !revealed && !gameOver && appMode == "MASTER") {
                revealed = true
                applyRoundScores()
                stopAudioPlayback()
                broadcastState()
            }
        }
    }

    private fun stopRoundTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun playSoundFrequency(frequency: Double) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val sampleRate = 44100
                val durationSeconds = 0.5
                val numSamples = (sampleRate * durationSeconds).toInt()
                val samples = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate
                    val envelope = Math.exp(-6.0 * t)
                    val sine = Math.sin(2.0 * Math.PI * frequency * t)
                    samples[i] = (20000.0 * envelope * sine).toInt().coerceIn(-32768, 32767).toShort()
                }

                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.write(samples, 0, samples.size)
                audioTrack.play()
                delay(600)
                audioTrack.stop()
                audioTrack.release()
            } catch (e: Exception) {
                Log.e("Sound", "Error: ${e.message}")
            }
        }
    }

    private fun playClickSound() {
        playSoundFrequency(600.0)
    }

    private fun toggleAudioPlayback() {
        if (isPlayingAudio) {
            stopAudioPlayback()
        } else {
            startAudioPlayback()
        }
    }

    private fun startAudioPlayback() {
        stopAudioPlayback()
        val url = currentSong.previewUrl
        if (url.isNotEmpty()) {
            try {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(applicationContext, Uri.parse(url))
                    setOnPreparedListener { mp ->
                        mp.start()
                        isPlayingAudio = true
                    }
                    setOnCompletionListener {
                        isPlayingAudio = false
                    }
                    prepareAsync()
                }
            } catch (e: Exception) {
                Log.e("Audio", "MediaPlayer error: ${e.message}")
            }
        }
    }

    private fun stopAudioPlayback() {
        mediaPlayer?.let {
            try {
                if (it.isPlaying) it.stop()
                it.release()
            } catch (e: Exception) {}
        }
        mediaPlayer = null
        isPlayingAudio = false
    }

    private fun nextRandomSong() {
        stopAudioPlayback()
        stopRoundTimer()

        val song = SongRepository.getRandomSong(currentCategory, playedSongIds)
        currentSong = song
        playedSongIds.add(song.id)

        currentTitleChoices.clear()
        if (currentCategory == SongCategory.GAME_TITLE) {
            val choices = SongRepository.generateTitleChoices(song)
            currentTitleChoices.addAll(choices)
        }

        lifecycleScope.launch {
            val detailed = SongRepository.fetchPreviewDetails(song)
            currentSong = detailed
            if (appMode == "MASTER") {
                startAudioPlayback()
                startRoundTimer()
                broadcastState()
            }
        }
    }

    private fun getPlayerInitials(name: String, index: Int): String {
        val trimmed = name.trim()
        return if (trimmed.isEmpty() || trimmed.startsWith("Player", ignoreCase = true) || trimmed.startsWith("Játékos", ignoreCase = true)) {
            "P${index + 1}"
        } else {
            trimmed.take(3).uppercase()
        }
    }

    @Composable
    fun LanguageSelector() {
        val haptic = LocalHapticFeedback.current
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Language.entries.forEach { lang ->
                val isSelected = currentLanguage == lang
                Button(
                    onClick = {
                        playClickSound()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentLanguage = lang
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) Color(0xFF00D2FF) else Color(0xFF1E293B)
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = lang.displayName.uppercase(),
                        color = if (isSelected) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }

    @Composable
    fun ModeSelectorScreen() {
        val haptic = LocalHapticFeedback.current
        var isSearching by remember { mutableStateOf(false) }
        val strings = currentLanguage.strings

        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopEnd),
                horizontalArrangement = Arrangement.End
            ) {
                LanguageSelector()
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    strings.appTitle,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Player Name Input
                OutlinedTextField(
                    value = myPlayerName,
                    onValueChange = { savePlayerName(it) },
                    label = { Text(strings.playerNameLabel, color = Color(0xFF94A3B8)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF00D2FF),
                        unfocusedBorderColor = Color(0xFF1E293B),
                        focusedContainerColor = Color(0xFF1E293B),
                        unfocusedContainerColor = Color(0xFF1E293B)
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                // 4 Game Categories / Modes Selector
                Text(strings.categoryLabel, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val catRows = listOf(
                        listOf(SongCategory.HUNGARIAN, SongCategory.INTERNATIONAL),
                        listOf(SongCategory.GAMEMUSIC, SongCategory.GAME_TITLE)
                    )

                    catRows.forEach { rowCats ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowCats.forEach { cat ->
                                val isSel = currentCategory == cat
                                Button(
                                    onClick = {
                                        playClickSound()
                                        saveCategory(cat)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSel) Color(0xFFFF4500) else Color(0xFF1E293B)
                                    ),
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        if (currentLanguage == Language.HU) cat.displayNameHu else cat.displayNameEn,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        playClickSound()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        startNativeMasterServer()
                        startUdpBroadcast()
                        appMode = "MASTER"
                        myPlayerIndex = 0
                        slotToIp[0] = "MASTER_IP"
                        nextRandomSong()
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4500)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(strings.startAsHost, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (!isSearching) {
                    Button(
                        onClick = {
                            playClickSound()
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isSearching = true
                            startUdpDiscovery()
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF00D2FF),
                            disabledContainerColor = Color(0xFF1E293B).copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = strings.joinGame,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .background(Color(0xFF1E293B), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (discoveredMasterIp == null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color(0xFF00D2FF))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(strings.searchingForHost, color = Color.White, fontSize = 15.sp)
                            }
                        } else {
                            Button(
                                onClick = {
                                    playClickSound()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    startNativeClient(discoveredMasterIp!!)
                                    appMode = "CLIENT"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(strings.connectToHost(discoveredMasterIp!!), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                var portText by remember { mutableStateOf(networkPort.toString()) }

                OutlinedTextField(
                    value = portText,
                    onValueChange = {
                        if (it.all { char -> char.isDigit() } && it.length <= 5) {
                            portText = it
                            it.toIntOrNull()?.let { p ->
                                if (p in 1..65535) {
                                    networkPort = p
                                }
                            }
                        }
                    },
                    label = { Text(strings.portLabel, color = Color(0xFF94A3B8)) },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF00D2FF),
                        unfocusedBorderColor = Color(0xFF1E293B),
                        focusedContainerColor = Color(0xFF1E293B),
                        unfocusedContainerColor = Color(0xFF1E293B)
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(strings.yourIp(ipAddress), color = Color.Gray, fontSize = 12.sp)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .align(Alignment.BottomCenter)
                    .background(backgroundColors[backgroundIndex])
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        changeBackgroundColor()
                    },
                contentAlignment = Alignment.Center
            ) {
                val colorName = strings.colors.getOrElse(backgroundIndex) { backgroundNames[backgroundIndex] }
                Text(
                    text = strings.playerTapFormat(myPlayerName, colorName),
                    color = if (backgroundColors[backgroundIndex] == Color(0xFFFFEB3B)) Color.Black else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }

    @Composable
    fun GameScreen(isMaster: Boolean) {
        val haptic = LocalHapticFeedback.current
        val strings = currentLanguage.strings

        val hasMyGuess = playerGuesses[myPlayerIndex] != null
        val showTimeWarning = roundTimerSeconds in 1..5 && !hasMyGuess && !revealed

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    playClickSound()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    resetToMainMenu()
                }) {
                    Text("X", fontSize = 24.sp, color = Color.Red, fontWeight = FontWeight.ExtraBold)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(strings.roundFormat(currentTurn), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("⏱ ${roundTimerSeconds}s", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = if (roundTimerSeconds <= 10) Color(0xFFEF4444) else Color(0xFF00D2FF))
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LanguageSelector()
                    Text(connectionStatus, color = if (connectionStatus == "Connected") Color.Green else Color.Red, fontSize = 11.sp)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Player Lamps & Scores Bar (Initials displayed: MAX 3 CHARS)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                playerScores.forEachIndexed { index, score ->
                    val isConnected = if (index == 0) true else slotToIp[index] != null
                    val isMe = index == myPlayerIndex
                    val hasGuessed = playerGuesses[index] != null

                    val lampColor = when {
                        !isConnected -> Color.DarkGray
                        hasGuessed -> Color(0xFF22C55E)
                        isMe -> Color(0xFF00D2FF)
                        else -> Color.Gray
                    }

                    val playerBgColor = if (isConnected) backgroundColors[playerBgIndices.getOrElse(index) { 0 }] else Color.Transparent
                    val initials = getPlayerInitials(playerNames.getOrElse(index) { "P${index + 1}" }, index)

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .background(lampColor, CircleShape)
                                .border(4.dp, playerBgColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(initials, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                        Text("$score pts", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Emergency 5-Second Warning Banner for Players Who Have Not Guessed Yet
            AnimatedVisibility(visible = showTimeWarning) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .background(Color(0xFFDC2626), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.timeWarning(roundTimerSeconds),
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Category Selector for Host inside GameScreen
            if (isMaster && !revealed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SongCategory.entries.forEach { cat ->
                        val isSel = currentCategory == cat
                        Button(
                            onClick = {
                                playClickSound()
                                saveCategory(cat)
                                nextRandomSong()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSel) Color(0xFFFF4500) else Color(0xFF1E293B)
                            ),
                            modifier = Modifier.padding(horizontal = 2.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                if (currentLanguage == Language.HU) cat.displayNameHu else cat.displayNameEn,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Audio Controls for Host
            if (isMaster && !revealed) {
                Button(
                    onClick = {
                        playClickSound()
                        toggleAudioPlayback()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPlayingAudio) Color(0xFFEF4444) else Color(0xFF22C55E)
                    ),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (isPlayingAudio) strings.stopPreview else strings.playPreview,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Winner Overlay Banner
            if (gameOver && winnerIndex != null) {
                val winnerName = playerNames.getOrElse(winnerIndex!!) { "Player ${winnerIndex!! + 1}" }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                        .background(Color(0xFFFFD700), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            strings.winnerFormat(winnerName, playerScores[winnerIndex!!]),
                            color = Color.Black,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        if (isMaster) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    playClickSound()
                                    resetGameScores()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
                            ) {
                                Text(strings.newGame, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Reveal Display OR Guess Input Widget
            if (revealed) {
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val correctGameTitle = SongRepository.getCleanGameTitle(currentSong)

                        if (currentCategory == SongCategory.GAME_TITLE) {
                            Text("🎮 Game: $correctGameTitle", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF00D2FF), textAlign = TextAlign.Center)
                            Text("\"${currentSong.title}\"", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Color.White, textAlign = TextAlign.Center)
                        } else if (currentCategory == SongCategory.GAMEMUSIC) {
                            Text("🎮 Game: $correctGameTitle", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF00D2FF), textAlign = TextAlign.Center)
                            Text("\"${currentSong.title}\"", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Color.White, textAlign = TextAlign.Center)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("📅 Released: ${currentSong.releaseYear}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFF4500))
                        } else {
                            Text("🎵 ${currentSong.artist}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00D2FF), textAlign = TextAlign.Center)
                            Text("\"${currentSong.title}\"", fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Color.White, textAlign = TextAlign.Center)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("📅 Released: ${currentSong.releaseYear}", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFF4500))
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Round Results:", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.Gray)

                        val roundPoints = calculateRoundPoints(currentSong.releaseYear, playerGuesses)

                        LazyColumn(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            itemsIndexed(playerGuesses) { pIdx, guessIdx ->
                                val isConnected = if (pIdx == 0) true else slotToIp[pIdx] != null
                                if (isConnected) {
                                    val pts = roundPoints[pIdx]
                                    val bgCol = backgroundColors[playerBgIndices.getOrElse(pIdx) { 0 }]
                                    val pName = playerNames.getOrElse(pIdx) { "Player ${pIdx + 1}" }

                                    val guessText = if (currentCategory == SongCategory.GAME_TITLE) {
                                        if (guessIdx != null && guessIdx in currentTitleChoices.indices) {
                                            "${('A' + guessIdx)}. ${currentTitleChoices[guessIdx]}"
                                        } else {
                                            "No Guess"
                                        }
                                    } else {
                                        "${guessIdx ?: "No Guess"}"
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                            .border(2.dp, bgCol, RoundedCornerShape(8.dp))
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("$pName: $guessText", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(
                                            if (currentCategory == SongCategory.GAME_TITLE) {
                                                if (pts == 1) "+1 Pt (CORRECT)" else "0 Pts"
                                            } else {
                                                when (pts) {
                                                    2 -> strings.exactMatch
                                                    1 -> strings.closestMatch
                                                    else -> strings.noPoints
                                                }
                                            },
                                            color = when (pts) {
                                                2, 1 -> Color(0xFF22C55E)
                                                else -> Color.Gray
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (currentCategory == SongCategory.GAME_TITLE) {
                    GameTitleWidget(
                        choices = currentTitleChoices,
                        currentGuess = playerGuesses[myPlayerIndex],
                        onChoiceSubmitted = { choiceIdx ->
                            submitMyGuess(choiceIdx)
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    YearGuessWidget(
                        currentGuess = playerGuesses[myPlayerIndex],
                        onGuessSubmitted = { year ->
                            submitMyGuess(year)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Master Bottom Controls
            if (isMaster) {
                val allConnectedGuessed = playerGuesses.indices.all { i ->
                    val isConnected = if (i == 0) true else slotToIp[i] != null
                    if (isConnected) playerGuesses[i] != null else true
                }

                if (!revealed) {
                    Button(
                        onClick = {
                            playClickSound()
                            revealed = true
                            applyRoundScores()
                            stopAudioPlayback()
                            stopRoundTimer()
                            broadcastState()
                        },
                        enabled = allConnectedGuessed,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00D2FF)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(strings.reveal, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                    }
                } else {
                    Button(
                        onClick = {
                            playClickSound()
                            revealed = false
                            currentTurn++
                            for (i in playerGuesses.indices) playerGuesses[i] = null
                            nextRandomSong()
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(strings.nextSong, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            } else {
                if (revealed) {
                    Text(strings.waitingForHost, color = Color.Gray, textAlign = TextAlign.Center)
                }
            }
        }
    }

    @Composable
    fun GameTitleWidget(
        choices: List<String>,
        currentGuess: Int?,
        onChoiceSubmitted: (Int) -> Unit,
        modifier: Modifier = Modifier
    ) {
        val strings = currentLanguage.strings
        val promptText = if (currentLanguage == Language.HU) "Tippeld meg a videójáték nevét:" else "Guess the name of the video game:"

        Card(
            modifier = modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                Text(promptText, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    choices.forEachIndexed { index, titleChoice ->
                        val isSelected = currentGuess == index
                        val optionLetter = ('A' + index).toString()
                        Button(
                            onClick = { onChoiceSubmitted(index) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) Color(0xFFFF4500) else Color(0xFF0F172A)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$optionLetter. ",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF00D2FF)
                                )
                                Text(
                                    text = titleChoice,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                if (currentGuess != null) {
                    Text(
                        text = strings.submittedGuess,
                        color = Color(0xFF22C55E),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }

    @Composable
    fun YearGuessWidget(
        currentGuess: Int?,
        onGuessSubmitted: (Int) -> Unit,
        modifier: Modifier = Modifier
    ) {
        val strings = currentLanguage.strings
        var selectedYear by remember { mutableIntStateOf(currentGuess ?: 1995) }

        val promptText = if (currentCategory == SongCategory.GAMEMUSIC) {
            if (currentLanguage == Language.HU) "Tippeld meg a videójáték megjelenési évszámát:" else "Guess the release year of the video game:"
        } else {
            strings.enterGuessPrompt
        }

        Card(
            modifier = modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(promptText, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    "$selectedYear",
                    fontSize = 50.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF00D2FF)
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Fine Adjustment Buttons (-10, -1, +1, +10)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { selectedYear = (selectedYear - 10).coerceAtLeast(1930) }) { Text("-10") }
                    Button(onClick = { selectedYear = (selectedYear - 1).coerceAtLeast(1930) }) { Text("-1") }
                    Button(onClick = { selectedYear = (selectedYear + 1).coerceAtMost(2025) }) { Text("+1") }
                    Button(onClick = { selectedYear = (selectedYear + 10).coerceAtMost(2025) }) { Text("+10") }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Quick Decade Presets: Formatted as 70s, 80s, 90s, 00s, 10s, 20s
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1970, 1980, 1990, 2000, 2010, 2020).forEach { year ->
                        val decadeLabel = "${year.toString().takeLast(2)}s"
                        FilterChip(
                            selected = selectedYear == year,
                            onClick = { selectedYear = year },
                            label = { Text(decadeLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        onGuessSubmitted(selectedYear)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (currentGuess != null) Color(0xFF22C55E) else Color(0xFFFF4500)
                    ),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (currentGuess != null) strings.submittedGuess else "SUBMIT GUESS ($selectedYear)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }

    private fun submitMyGuess(guessValue: Int) {
        playClickSound()
        playerGuesses[myPlayerIndex] = guessValue
        if (appMode == "CLIENT") {
            sendNetworkMessage("CMD_GUESS:$guessValue")
        } else {
            broadcastState()
        }
    }

    private fun calculateRoundPoints(targetYear: Int, guesses: List<Int?>): List<Int> {
        if (currentCategory == SongCategory.GAME_TITLE) {
            val correctTitle = SongRepository.getCleanGameTitle(currentSong)
            val correctIndex = currentTitleChoices.indexOf(correctTitle)
            return guesses.map { guessIndex ->
                if (guessIndex != null && guessIndex == correctIndex) 1 else 0
            }
        }

        val validGuesses = guesses.mapIndexed { idx, g -> idx to g }.filter { it.second != null }
        if (validGuesses.isEmpty()) return List(4) { 0 }

        val distances = validGuesses.map { (idx, g) -> idx to abs(g!! - targetYear) }
        val exactMatchIndices = distances.filter { it.second == 0 }.map { it.first }

        val points = MutableList(4) { 0 }
        if (exactMatchIndices.isNotEmpty()) {
            exactMatchIndices.forEach { points[it] = 2 }
        } else {
            val minDistance = distances.minOf { it.second }
            val closestIndices = distances.filter { it.second == minDistance }.map { it.first }
            closestIndices.forEach { points[it] = 1 }
        }

        return points
    }

    private fun applyRoundScores() {
        val roundPoints = calculateRoundPoints(currentSong.releaseYear, playerGuesses)
        for (i in 0..3) {
            playerScores[i] += roundPoints[i]
            if (playerScores[i] >= 10 && !gameOver) {
                gameOver = true
                winnerIndex = i
            }
        }
    }

    private fun resetGameScores() {
        gameOver = false
        winnerIndex = null
        currentTurn = 1
        for (i in 0..3) {
            playerScores[i] = 0
            playerGuesses[i] = null
        }
        playedSongIds.clear()
        nextRandomSong()
    }

    private fun changeBackgroundColor() {
        playClickSound()
        backgroundIndex = (backgroundIndex + 1) % backgroundColors.size
        playerBgIndices[myPlayerIndex] = backgroundIndex
        if (appMode == "CLIENT") {
            sendNetworkMessage("CMD_BG_INDEX:$backgroundIndex")
        } else if (appMode == "MASTER") {
            broadcastState()
        }
    }

    private fun resetToMainMenu() {
        stopAudioPlayback()
        stopRoundTimer()
        stopService(Intent(this, NetworkService::class.java))
        isUdpRunning = false
        udpSocket?.close()
        udpSocket = null

        currentTurn = 1
        revealed = false
        gameOver = false
        winnerIndex = null
        for (i in 0..3) {
            playerGuesses[i] = null
            playerScores[i] = 0
            slotToIp[i] = null
        }
        appMode = "SELECT"
        connectionStatus = "Disconnected"
        discoveredMasterIp = null
    }

    // Networking logic
    private fun handleNetworkEvent(event: String, remoteId: String, message: String?) {
        when (event) {
            NetworkService.EVENT_OPEN -> {
                if (appMode == "MASTER") {
                    handleNewClient(remoteId)
                } else {
                    connectionStatus = "Connected"
                }
            }
            NetworkService.EVENT_CLOSE -> {
                if (appMode == "MASTER") {
                    handleClientDisconnected(remoteId)
                } else {
                    connectionStatus = "Disconnected"
                }
            }
            NetworkService.EVENT_MESSAGE -> {
                if (message != null) {
                    handleIncomingMessage(remoteId, message)
                }
            }
        }
    }

    private fun handleNewClient(remoteId: String) {
        val normalizedRemoteId = normalizeIp(remoteId)
        val existingSlot = slotToIp.indexOf(normalizedRemoteId)
        if (existingSlot == -1) {
            val emptySlot = slotToIp.indexOfFirst { it == null }
            if (emptySlot != -1) {
                slotToIp[emptySlot] = normalizedRemoteId
                broadcastState()
            }
        }
    }

    private fun handleClientDisconnected(remoteId: String) {
        val normalizedRemoteId = normalizeIp(remoteId)
        val slot = slotToIp.indexOf(normalizedRemoteId)
        if (slot != -1) {
            slotToIp[slot] = null
            playerGuesses[slot] = null
            playerScores[slot] = 0
            playerBgIndices[slot] = 0
            playerNames[slot] = "Player ${slot + 1}"
            broadcastState()
        }
    }

    private fun handleIncomingMessage(clientId: String, line: String) {
        if (appMode == "CLIENT") {
            try {
                // Client parses full game state from Master
                val parts = line.split(";;")
                if (parts.size >= 12) {
                    myPlayerIndex = parts[0].toInt()
                    currentTurn = parts[1].toInt()
                    revealed = parts[2] == "1"
                    gameOver = parts[3] == "1"
                    winnerIndex = parts[4].toIntOrNull()?.takeIf { it >= 0 }

                    val songTitle = parts[5]
                    val songArtist = parts[6]
                    val releaseYear = parts[7].toInt()
                    val previewUrl = parts[8]

                    val categoryName = parts.getOrNull(13) ?: SongCategory.HUNGARIAN.name
                    currentCategory = try {
                        SongCategory.valueOf(categoryName)
                    } catch (e: Exception) {
                        SongCategory.HUNGARIAN
                    }

                    currentSong = Song("net", songTitle, songArtist, releaseYear, previewUrl, category = currentCategory)

                    val guessesStr = parts[9].split(",")
                    for (i in 0..3) {
                        playerGuesses[i] = guessesStr.getOrNull(i)?.toIntOrNull()
                    }

                    val scoresStr = parts[10].split(",")
                    for (i in 0..3) {
                        playerScores[i] = scoresStr.getOrNull(i)?.toIntOrNull() ?: 0
                    }

                    val bgStr = parts[11].split(",")
                    for (i in 0..3) {
                        bgStr.getOrNull(i)?.toIntOrNull()?.let { playerBgIndices[i] = it }
                    }

                    if (parts.size >= 13) {
                        parts[12].toIntOrNull()?.let { roundTimerSeconds = it }
                    }

                    if (parts.size >= 15) {
                        val namesList = parts[14].split(",")
                        for (i in 0..3) {
                            namesList.getOrNull(i)?.let { if (it.isNotEmpty()) playerNames[i] = it }
                        }
                    }

                    if (parts.size >= 16) {
                        val choicesList = parts[15].split("|").filter { it.isNotEmpty() }
                        currentTitleChoices.clear()
                        currentTitleChoices.addAll(choicesList)
                    }
                }
            } catch (e: Exception) {
                Log.e("NETWORK", "Error parsing state: ${e.message}")
            }
            return
        }

        // Master handling client commands
        val normalizedClientId = normalizeIp(clientId)
        val slot = slotToIp.indexOf(normalizedClientId)
        if (slot == -1) return

        if (line.startsWith("CMD_GUESS:")) {
            val guessVal = line.substringAfter("CMD_GUESS:").toIntOrNull()
            if (guessVal != null) {
                playerGuesses[slot] = guessVal
                broadcastState()
            }
        } else if (line.startsWith("CMD_BG_INDEX:")) {
            val bgIdx = line.substringAfter("CMD_BG_INDEX:").toIntOrNull()
            if (bgIdx != null && bgIdx in backgroundColors.indices) {
                playerBgIndices[slot] = bgIdx
                broadcastState()
            }
        } else if (line.startsWith("CMD_PLAYER_NAME:")) {
            val name = line.substringAfter("CMD_PLAYER_NAME:").trim()
            if (name.isNotEmpty()) {
                playerNames[slot] = name
                broadcastState()
            }
        } else if (line.startsWith("CMD_CATEGORY:")) {
            val catName = line.substringAfter("CMD_CATEGORY:").trim()
            try {
                currentCategory = SongCategory.valueOf(catName)
                nextRandomSong()
            } catch (e: Exception) {}
        }
    }

    private fun startNativeMasterServer() {
        val intent = Intent(this, NetworkService::class.java).apply {
            action = NetworkService.ACTION_START_SERVER
            putExtra(NetworkService.EXTRA_PORT, networkPort)
        }
        ContextCompat.startForegroundService(this, intent)
        connectionStatus = "Connected"
    }

    private fun startNativeClient(hostIp: String) {
        isUdpRunning = false
        udpSocket?.close()
        val intent = Intent(this, NetworkService::class.java).apply {
            action = NetworkService.ACTION_START_CLIENT
            putExtra(NetworkService.EXTRA_IP, hostIp)
            putExtra(NetworkService.EXTRA_PORT, networkPort)
        }
        ContextCompat.startForegroundService(this, intent)
        sendNetworkMessage("CMD_PLAYER_NAME:$myPlayerName")
    }

    private fun sendNetworkMessage(message: String) {
        val intent = Intent(this, NetworkService::class.java).apply {
            action = NetworkService.ACTION_SEND_MESSAGE
            putExtra(NetworkService.EXTRA_MESSAGE, message)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun broadcastState() {
        if (appMode != "MASTER") return

        val revStr = if (revealed) "1" else "0"
        val goStr = if (gameOver) "1" else "0"
        val winStr = (winnerIndex ?: -1).toString()
        val guessesStr = playerGuesses.joinToString(",") { it?.toString() ?: "N" }
        val scoresStr = playerScores.joinToString(",")
        val bgStr = playerBgIndices.joinToString(",")
        val namesStr = playerNames.joinToString(",") { it.replace(";", "").replace(",", "") }
        val choicesStr = currentTitleChoices.joinToString("|")

        val commonData = "$currentTurn;;$revStr;;$goStr;;$winStr;;${currentSong.title};;${currentSong.artist};;${currentSong.releaseYear};;${currentSong.previewUrl};;$guessesStr;;$scoresStr;;$bgStr;;$roundTimerSeconds;;${currentCategory.name};;$namesStr;;$choicesStr"

        for (i in 1..3) {
            val targetIp = slotToIp[i]
            if (targetIp != null) {
                val intent = Intent(this, NetworkService::class.java).apply {
                    action = NetworkService.ACTION_SEND_MESSAGE
                    putExtra(NetworkService.EXTRA_IP, targetIp)
                    putExtra(NetworkService.EXTRA_MESSAGE, "$i;;$commonData")
                }
                ContextCompat.startForegroundService(this, intent)
            }
        }
    }

    private fun startUdpBroadcast() {
        isUdpRunning = true
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val socket = DatagramSocket()
                socket.broadcast = true
                val messageStr = "ZENETIPP_MASTER_PING:$networkPort"
                val sendData = messageStr.toByteArray()
                val broadcastAddress = InetAddress.getByName("255.255.255.255")
                while (isUdpRunning) {
                    val packet = DatagramPacket(sendData, sendData.size, broadcastAddress, 8888)
                    socket.send(packet)
                    delay(1000)
                }
                socket.close()
            } catch (e: Exception) {}
        }
    }

    private fun startUdpDiscovery() {
        isUdpRunning = true
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                udpSocket?.close()
                udpSocket = DatagramSocket(8888)
                val receiveBuffer = ByteArray(1024)
                while (isUdpRunning) {
                    val packet = DatagramPacket(receiveBuffer, receiveBuffer.size)
                    udpSocket?.receive(packet)
                    val receivedMessage = String(packet.data, 0, packet.length)
                    if (receivedMessage.startsWith("ZENETIPP_MASTER_PING:")) {
                        val senderIp = packet.address.hostAddress
                        withContext(Dispatchers.Main) {
                            discoveredMasterIp = senderIp
                            connectionStatus = "Found Host: $senderIp"
                        }
                    }
                }
            } catch (e: Exception) {}
        }
    }

    private fun getLocalIpAddress(context: Context): String {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ip = wm.connectionInfo.ipAddress
        return String.format("%d.%d.%d.%d", (ip and 0xff), (ip shr 8 and 0xff), (ip shr 16 and 0xff), (ip shr 24 and 0xff))
    }

    private fun normalizeIp(ip: String): String {
        return when {
            ip.contains(":") -> if (ip.contains(".")) ip.substringAfterLast(":") else ip
            else -> ip
        }.trim().removePrefix("/")
    }
}
