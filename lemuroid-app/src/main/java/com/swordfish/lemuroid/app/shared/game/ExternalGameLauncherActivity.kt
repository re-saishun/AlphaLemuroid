package com.swordfish.lemuroid.app.shared.game

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import androidx.compose.ui.graphics.toArgb
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.resolveAppColorScheme
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.ImmersiveActivity
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.app.shared.settings.ScreenRotation
import com.swordfish.lemuroid.app.tv.channel.ChannelUpdateWork
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.app.utils.android.displayErrorDialog
import com.swordfish.lemuroid.common.animationDuration
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeLaunch
import com.swordfish.lemuroid.common.longAnimationDuration
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * This activity is used as an entry point when launching games from external shortcuts. This activity
 * still runs in the main process so it can peek into background job status and wait for them to
 * complete.
 */
@OptIn(FlowPreview::class)
class ExternalGameLauncherActivity : ImmersiveActivity() {
    @Inject
    lateinit var retrogradeDatabase: RetrogradeDatabase

    @Inject
    lateinit var gameLaunchTaskHandler: GameLaunchTaskHandler

    @Inject
    lateinit var coresSelection: CoresSelection

    @Inject
    lateinit var gameLauncher: GameLauncher

    private val loadingState = MutableStateFlow(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScreenRotation.apply(this)

        setContentView(R.layout.activity_loading)
        val colors = resolveAppColorScheme(this)
        window.decorView.setBackgroundColor(colors.background.toArgb())
        findViewById<ProgressBar>(R.id.progressBar)?.indeterminateTintList =
            ColorStateList.valueOf(colors.primary.toArgb())
        if (savedInstanceState == null) {
            // ManabuPatch: terima juga panggilan frontend eksternal (ROM path/URI).
            val request = id.manabupatch.ManabuExternalLaunch.parse(intent)

            lifecycleScope.launch {
                loadingState.value = true
                try {
                    when (request) {
                        is id.manabupatch.ManabuExternalLaunch.Result.Shortcut ->
                            loadGame(request.gameId)
                        is id.manabupatch.ManabuExternalLaunch.Result.Rom ->
                            loadRom(request.uri, request.systemId)
                        else -> displayRomErrorMessage("Intent tidak dikenali.")
                    }
                } catch (e: Throwable) {
                    Timber.e(e, "ManabuPatch external launch failed")
                    displayErrorMessage()
                }
                loadingState.value = false
            }

            launchOnState(Lifecycle.State.RESUMED) {
                initializeLoadingFlow(loadingState)
            }
        }
    }

    private suspend fun initializeLoadingFlow(loadingSubject: MutableStateFlow<Boolean>) {
        loadingSubject
            .debounce(longAnimationDuration().toLong())
            .collect {
                findViewById<View>(R.id.progressBar).isVisible = it
            }
    }

    private suspend fun loadGame(gameId: Int) {
        waitPendingOperations()

        val game =
            retrogradeDatabase.gameDao().selectById(gameId)
                ?: throw IllegalArgumentException("Game not found: $gameId")

        delay(animationDuration().toLong())

        val gameLaunchSuccessful =
            gameLauncher.launchGameAsync(
                this,
                game,
                true,
                TVHelper.isTV(applicationContext),
                onLaunchRejected = { finish() },
            )

        if (!gameLaunchSuccessful) {
            finish()
        }
    }

    // ManabuPatch: resolusi ROM dari frontend eksternal.
    private suspend fun loadRom(
        uri: android.net.Uri,
        systemHint: String?,
    ) {
        waitPendingOperations()
        val dao = retrogradeDatabase.gameDao()
        val fileName = id.manabupatch.ManabuExternalLaunch.fileNameOf(uri)
        val game =
            withContext(Dispatchers.IO) {
                // 1) Sudah ada di library? Cocokkan URI persis, lalu nama file.
                val candidates =
                    listOfNotNull(
                        uri.toString(),
                        uri.path?.let { android.net.Uri.fromFile(java.io.File(it)).toString() },
                        uri.path,
                    ).distinct()
                candidates.firstNotNullOfOrNull { dao.selectByFileUri(it) }
                    ?: dao.selectByFileName(fileName)
                        .let { matches ->
                            matches.firstOrNull { systemHint == null || it.systemId == systemHint }
                                ?: matches.firstOrNull()
                        }
                    // 2) Belum ada: impor satu file ini ke library lalu jalankan.
                    ?: importSingleRom(uri, fileName, systemHint)
            }
        if (game == null) {
            displayRomErrorMessage(
                "ROM \"$fileName\" belum ada di library ManabuPatch dan sistemnya " +
                    "tidak dikenali dari ekstensi. Tambahkan folder ROM dulu di " +
                    "ManabuPatch (Library), lalu panggil lagi dari frontend.",
            )
            return
        }
        // ManabuPatch/RetroHrai: .gba/.gb/.gbc selalu core GBA DS.
        if (game.systemId == "gba") {
            runCatching {
                coresSelection.updateCoreConfigForSystem(
                    com.swordfish.lemuroid.lib.library.GameSystem.findById("gba"),
                    com.swordfish.lemuroid.lib.library.CoreID.GBA_DS,
                )
            }
        }
        delay(animationDuration().toLong())
        val ok =
            gameLauncher.launchGameAsync(
                this,
                game,
                true,
                TVHelper.isTV(applicationContext),
                onLaunchRejected = { finish() },
            )
        if (!ok) finish()
    }

    private fun importSingleRom(
        uri: android.net.Uri,
        fileName: String,
        systemHint: String?,
    ): Game? {
        // Semua platform Alpha: ekstensi -> sistem lewat registry GameSystem
        // Alpha sendiri (uniqueExtensions dulu, lalu supportedExtensions),
        // core default sistem itu yang jalan. GB/GBC/GBA khusus core GBA DS.
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val registrySystem =
            if (ext in listOf("gb", "gbc", "gba")) {
                "gba"
            } else {
                val systems = com.swordfish.lemuroid.lib.library.GameSystem.all()
                (systems.firstOrNull { ext in it.uniqueExtensions }
                    ?: systems.firstOrNull { ext in it.supportedExtensions })
                    ?.id?.dbname
            }
        val systemId =
            systemHint
                ?: registrySystem
                ?: id.manabupatch.ManabuExternalLaunch.systemFromExtension(fileName)
                ?: return null
        // Simpan izin baca content:// kalau frontend memberi grant persisten.
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        val now = System.currentTimeMillis()
        val game =
            Game(
                fileName = fileName,
                fileUri = uri.toString(),
                title = fileName.substringBeforeLast('.'),
                systemId = systemId,
                developer = null,
                coverFrontUrl = null,
                lastIndexedAt = now,
            )
        val id = retrogradeDatabase.gameDao().insert(listOf(game)).firstOrNull() ?: return null
        return game.copy(id = id.toInt())
    }

    private fun displayRomErrorMessage(message: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle("ManabuPatch")
            .setMessage(message)
            .setPositiveButton(R.string.ok) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private suspend fun waitPendingOperations() {
        getLoadingLiveData()
            .filter { !it }
            .first()
    }

    private fun displayErrorMessage() {
        displayErrorDialog(R.string.game_loader_error_load_game, R.string.ok) { finish() }
    }

    private fun getLoadingLiveData(): Flow<Boolean> {
        val monitor = PendingOperationsMonitor(applicationContext)
        return if (TVHelper.isTV(applicationContext)) {
            monitor.anyOperationInProgress()
        } else {
            monitor.anyGameBlockingOperationInProgress()
        }
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {
            BaseGameActivity.REQUEST_PLAY_GAME -> {
                val isLeanback = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_LEANBACK) == true
                val isRestart = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_RESTART) == true
                val exitApp = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_EXIT_APP) == true

                GlobalScope.safeLaunch {
                    runCatching {
                        if (isLeanback) {
                            ChannelUpdateWork.enqueue(applicationContext)
                        }
                        gameLaunchTaskHandler.handleGameFinish(false, this@ExternalGameLauncherActivity, resultCode, data)
                    }.onFailure { Timber.e(it, "Failed to handle game finish") }
                    val game = data?.extras?.getSerializable(BaseGameActivity.PLAY_GAME_RESULT_GAME) as? Game
                    if (exitApp) {
                        withContext(Dispatchers.Main) {
                            finishAndRemoveTask()
                        }
                    } else if (isRestart && game != null) {
                        val loadSave = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_LOAD_SAVE) == true
                        GameProcessLock.waitForProcessExit(applicationContext)
                        withContext(Dispatchers.Main) {
                            val relaunched =
                                gameLauncher.launchGameAsync(
                                    this@ExternalGameLauncherActivity,
                                    game,
                                    loadSave,
                                    TVHelper.isTV(applicationContext),
                                    onLaunchRejected = { finish() },
                                )
                            if (!relaunched) {
                                finish()
                            }
                        }
                    } else {
                        // ManabuPatch: keluar game balik ke frontend (RetroHrai), task bersih.
                        finishAndRemoveTask()
                    }
                }
            }
        }
    }
}
