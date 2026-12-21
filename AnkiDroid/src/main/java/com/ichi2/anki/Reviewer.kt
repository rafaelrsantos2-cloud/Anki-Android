// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: Copyright (c) 2011 Kostas Spyropoulos <inigo.aldana@gmail.com>
// SPDX-FileCopyrightText: Copyright (c) 2014 Bruno Romero de Azevedo <brunodea@inf.ufsm.br>

package com.ichi2.anki

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Parcelable
import android.text.SpannableString
import android.text.style.UnderlineSpan
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.SubMenu
import android.view.TouchDelegate
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo.TouchDelegateInfo
import android.webkit.WebView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.CheckResult
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.IntDef
import androidx.annotation.RequiresApi
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.view.menu.MenuBuilder
import androidx.appcompat.widget.ThemeUtils
import androidx.appcompat.widget.Toolbar
import androidx.appcompat.widget.TooltipCompat
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type.displayCutout
import androidx.core.view.WindowInsetsCompat.Type.ime
import androidx.core.view.WindowInsetsCompat.Type.navigationBars
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isGone
import androidx.core.view.updateLayoutParams
import androidx.core.view.updateMargins
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import anki.frontend.SetSchedulingStatesRequest
import anki.scheduler.CardAnswer.Rating
import com.google.android.material.color.MaterialColors
import com.google.android.material.snackbar.Snackbar
import com.ichi2.anki.CollectionManager.TR
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.Whiteboard.Companion.createInstance
import com.ichi2.anki.Whiteboard.OnPaintColorChangeListener
import com.ichi2.anki.cardviewer.Gesture
import com.ichi2.anki.cardviewer.ViewerCommand
import com.ichi2.anki.common.annotations.NeedsTest
import com.ichi2.anki.common.crashreporting.CrashReportService
import com.ichi2.anki.common.destinations.CardInfoDestination
import com.ichi2.anki.common.destinations.CardInfoDestination.EntryPoint
import com.ichi2.anki.common.destinations.NoteEditorDestination
import com.ichi2.anki.common.destinations.navigate
import com.ichi2.anki.common.preferences.sharedPrefs
import com.ichi2.anki.common.time.TimeManager
import com.ichi2.anki.common.utils.android.HandlerUtils.executeFunctionWithDelay
import com.ichi2.anki.common.utils.android.HandlerUtils.getDefaultLooper
import com.ichi2.anki.common.utils.android.showThemedToast
import com.ichi2.anki.libanki.Card
import com.ichi2.anki.libanki.CardId
import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.QueueType
import com.ichi2.anki.libanki.redoAvailable
import com.ichi2.anki.libanki.redoLabel
import com.ichi2.anki.libanki.sched.Counts
import com.ichi2.anki.libanki.sched.CurrentQueueState
import com.ichi2.anki.libanki.undoAvailable
import com.ichi2.anki.libanki.undoLabel
import com.ichi2.anki.multimedia.audio.AudioRecordingController
import com.ichi2.anki.multimedia.audio.AudioRecordingController.Companion.generateTempAudioFile
import com.ichi2.anki.multimedia.audio.AudioRecordingController.Companion.isAudioRecordingSaved
import com.ichi2.anki.multimedia.audio.AudioRecordingController.Companion.isRecording
import com.ichi2.anki.multimedia.audio.AudioRecordingController.Companion.setEditorStatus
import com.ichi2.anki.multimedia.audio.AudioRecordingController.Companion.tempAudioPath
import com.ichi2.anki.multimedia.audio.AudioRecordingController.RecordingState
import com.ichi2.anki.observability.undoableOp
import com.ichi2.anki.pages.PostRequestUri
import com.ichi2.anki.pages.toIntent
import com.ichi2.anki.reviewer.ActionButtons
import com.ichi2.anki.reviewer.AnswerButtons.Companion.getBackgroundColors
import com.ichi2.anki.reviewer.AnswerButtons.Companion.getTextColors
import com.ichi2.anki.reviewer.AnswerTimer
import com.ichi2.anki.reviewer.AutomaticAnswerAction
import com.ichi2.anki.reviewer.Binding
import com.ichi2.anki.reviewer.BindingMap
import com.ichi2.anki.reviewer.BindingProcessor
import com.ichi2.anki.reviewer.CardMarker
import com.ichi2.anki.reviewer.CardSide
import com.ichi2.anki.reviewer.FullScreenMode
import com.ichi2.anki.reviewer.FullScreenMode.Companion.isFullScreenReview
import com.ichi2.anki.reviewer.ReviewerBinding
import com.ichi2.anki.reviewer.ReviewerUi
import com.ichi2.anki.scheduling.ForgetCardsDialog
import com.ichi2.anki.scheduling.SetDueDateDialog
import com.ichi2.anki.scheduling.registerOnForgetHandler
import com.ichi2.anki.servicelayer.NoteService.isMarked
import com.ichi2.anki.servicelayer.NoteService.toggleMark
import com.ichi2.anki.settings.Prefs
import com.ichi2.anki.settings.enums.DayTheme
import com.ichi2.anki.snackbar.showSnackbar
import com.ichi2.anki.startup.ensureStorageIsReady
import com.ichi2.anki.ui.internationalization.sentenceCase
import com.ichi2.anki.ui.windows.reviewer.ReviewerFragment
import com.ichi2.anki.utils.ext.cardStatsNoCardClean
import com.ichi2.anki.utils.ext.flag
import com.ichi2.anki.utils.ext.getLongOrNull
import com.ichi2.anki.utils.ext.setUserFlagForCards
import com.ichi2.anki.utils.ext.showDialogFragment
import com.ichi2.anki.utils.remainingTime
import com.ichi2.themes.Themes
import com.ichi2.themes.Themes.currentTheme
import com.ichi2.utils.Permissions.canRecordAudio
import com.ichi2.utils.ViewGroupUtils.setRenderWorkaround
import com.ichi2.utils.cancelable
import com.ichi2.utils.dp
import com.ichi2.utils.iconAlpha
import com.ichi2.utils.increaseHorizontalPaddingOfOverflowMenuIcons
import com.ichi2.utils.input
import com.ichi2.utils.message
import com.ichi2.utils.negativeButton
import com.ichi2.utils.neutralButton
import com.ichi2.utils.positiveButton
import com.ichi2.utils.show
import com.ichi2.utils.tintOverflowMenuIcons
import com.ichi2.utils.title
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import kotlin.coroutines.resume

@Suppress("LeakingThis")
@NeedsTest("#14709: Timebox shouldn't appear instantly when the Reviewer is opened")
open class Reviewer :
    AbstractFlashcardViewer(),
    ReviewerUi,
    BindingProcessor<ReviewerBinding, ViewerCommand> {
    private var queueState: CurrentQueueState? = null
    private val customSchedulingKey = TimeManager.time.intTimeMS().toString()
    private var hasDrawerSwipeConflicts = false
    private var showWhiteboard = true
    private var prefFullscreenReview = false

    /** Immersive review: whether the system bars are currently swiped back into view */
    private var immersiveBarsVisible = true
    private lateinit var colorPalette: LinearLayout
    private var toggleStylus = false
    private var isEraserMode = false
    private var previousCardId: CardId? = null

    // A flag that determines if the SchedulingStates in CurrentQueueState are
    // safe to persist in the database when answering a card. This is used to
    // ensure that the custom JS scheduler has persisted its SchedulingStates
    // back to the Reviewer before we save it to the database. If the custom
    // scheduler has not been configured, then it is safe to immediately set
    // this to true
    //
    // This flag should be set to false when we show the front of the card
    // and only set to true once we know the custom scheduler has finished its
    // execution, or set to true immediately if the custom scheduler has not
    // been configured
    private var statesMutated = false

    // TODO: Consider extracting to ViewModel
    // Card counts
    private var newCount: SpannableString? = null
    private var lrnCount: SpannableString? = null
    private var revCount: SpannableString? = null
    private lateinit var textBarNew: TextView
    private lateinit var textBarLearn: TextView
    private lateinit var textBarReview: TextView
    private lateinit var answerTimer: AnswerTimer
    private var prefHideDueCount = false

    // Whiteboard
    var prefWhiteboard = false

    @get:CheckResult
    @get:VisibleForTesting(otherwise = VisibleForTesting.NONE)
    var whiteboard: Whiteboard? = null
        protected set

    // Record Audio
    private var isMicToolBarVisible = false

    /** Controller for 'Voice Playback' feature */
    private var audioRecordingController: AudioRecordingController? = null
    private var isAudioUIInitialized = false
    private lateinit var micToolBarLayer: LinearLayout

    // ETA
    private var eta = 0
    private var prefShowETA = false

    /** Handle Mark/Flag state of cards  */
    @VisibleForTesting
    internal var cardMarker: CardMarker? = null

    // Preferences from the collection
    private var showRemainingCardCount = false
    private var stopTimerOnAnswer = false
    private val actionButtons = ActionButtons()
    private lateinit var toolbar: Toolbar

    @VisibleForTesting
    protected open lateinit var processor: BindingMap<ReviewerBinding, ViewerCommand>

    private val addNoteLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
            FlashCardViewerResultCallback(),
        )

    override fun onCreate(savedInstanceState: Bundle?) {
        if (showedActivityFailedScreen(savedInstanceState)) {
            return
        }
        super.onCreate(savedInstanceState)
        if (!ensureStorageIsReady()) {
            return
        }
        if (Prefs.devBottomNavEnabled) {
            showBackIcon()
        }
        colorPalette = findViewById(R.id.whiteboard_editor)
        answerTimer = AnswerTimer(findViewById(R.id.card_time))
        textBarNew = findViewById(R.id.new_number)
        textBarLearn = findViewById(R.id.learn_number)
        textBarReview = findViewById(R.id.review_number)
        toolbar = findViewById(R.id.toolbar)
        micToolBarLayer = findViewById(R.id.mic_tool_bar_layer)
        processor = BindingMap(sharedPrefs(), ViewerCommand.entries, this)
        setupEdgeToEdge()
        if (!sharedPrefs().getBoolean("showDeckTitle", false)) {
            // avoid showing "AnkiDroid"
            supportActionBar?.title = ""
        }
        startLoadingCollection()
        registerOnForgetHandler { listOf(currentCardId!!) }
        previousCardId = savedInstanceState?.getLongOrNull(KEY_PREVIOUS_CARD_ID)
    }

    override fun onPause() {
        answerTimer.pause()
        super.onPause()
    }

    override fun onResume() {
        when {
            stopTimerOnAnswer && isDisplayingAnswer -> {}
            else -> launchCatchingTask { answerTimer.resume() }
        }
        super.onResume()
        // ao abrir a revisao e ao voltar para o app: busca o que foi feito em outro aparelho
        val voltou = RafaelBackgroundSync.consumirRetorno()
        if (voltou || !rafaelSincronizouAoAbrir) {
            rafaelSincronizouAoAbrir = true
            if (RafaelBastao.ativo()) rafaelConferirBastao() else rafaelSincronizarNaRevisao()
        }
        rafaelAtualizarFaixa()
        rafaelUltimaAtividadeMs = System.currentTimeMillis()
        rafaelIniciarChecagemDeSync()
        if (typeAnswer?.autoFocusEditText() == true) {
            answerField?.focusWithKeyboard()
        }
    }

    /**
     * AnkiDroid Rafael: ao voltar para o app com a revisao aberta, busca as mudancas feitas no PC
     * e recarrega o card atual (na pergunta), para nao revisar com dados antigos.
     */
    // region AnkiDroid Rafael: "?" no botao de sincronizar quando ha mudancas nao sincronizadas

    private var rafaelSyncPendente = false
    private var rafaelChecagemDeSyncIniciada = false
    private var rafaelSincronizouAoAbrir = false
    private var rafaelSincronizando = false
    private var rafaelUltimaAtividadeMs = System.currentTimeMillis()
    private var rafaelUltimaSyncParadoMs = 0L

    /** qualquer toque ou tecla conta como atividade; o primeiro toque depois de um tempo parado confere os outros aparelhos */
    override fun onUserInteraction() {
        super.onUserInteraction()
        val agora = System.currentTimeMillis()
        val parado = agora - rafaelUltimaAtividadeMs
        rafaelUltimaAtividadeMs = agora
        rafaelUltimaSyncParadoMs = 0L
        if (parado >= 45_000L) rafaelSincronizarNaRevisao()
    }

    private fun rafaelIconeSync(pendente: Boolean): android.graphics.drawable.Drawable? {
        val base = ContextCompat.getDrawable(this, R.drawable.ic_sync)?.mutate() ?: return null
        return if (pendente) RafaelSyncPendenteDrawable(base) else base
    }

    private fun rafaelDefinirSyncPendente(pendente: Boolean) {
        if (rafaelSyncPendente == pendente) return
        rafaelSyncPendente = pendente
        refreshActionBar()
        rafaelBotaoSincronizarLateral?.setImageDrawable(rafaelIconeSync(pendente))
    }

    /** Consulta o AnkiWeb: ha algo a enviar ou a receber? */
    private suspend fun rafaelChecarSyncPendente() {
        if (!isLoggedIn() || !com.ichi2.utils.NetworkUtils.isOnline) return
        val auth = syncAuth() ?: return
        val status =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { CollectionManager.getBackend().syncStatus(auth) }.getOrNull()
            } ?: return
        rafaelDefinirSyncPendente(
            status.required == anki.sync.SyncStatusResponse.Required.NORMAL_SYNC ||
                status.required == anki.sync.SyncStatusResponse.Required.FULL_SYNC,
        )
    }

    /** Com a revisao na tela, confere a cada 2 minutos (pega tambem o que mudou no PC) */
    private fun rafaelIniciarChecagemDeSync() {
        if (rafaelChecagemDeSyncIniciada) return
        rafaelChecagemDeSyncIniciada = true
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                var ultimaChecagemMs = 0L
                while (true) {
                    try {
                        val agora = System.currentTimeMillis()
                        if (RafaelBastao.modoSemInternet) {
                            // modo sem internet: assim que a conexao voltar, envia e sai do modo
                            if (com.ichi2.utils.NetworkUtils.isOnline) rafaelConferirBastao()
                        } else if (agora - rafaelUltimaAtividadeMs >= 45_000L) {
                            // parado ha 45 s: envia e recebe sem mexer na tela; depois repete a cada 2 minutos
                            if (agora - rafaelUltimaSyncParadoMs >= 120_000L) {
                                rafaelUltimaSyncParadoMs = agora
                                rafaelSincronizarNaRevisao(silencioso = true)
                            }
                        } else if (agora - ultimaChecagemMs >= 120_000L) {
                            ultimaChecagemMs = agora
                            rafaelChecarSyncPendente()
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w(e, "checagem de sync pendente falhou")
                    }
                    kotlinx.coroutines.delay(20_000L)
                }
            }
        }
    }

    // endregion

    override fun rafaelSincronizarPeloBotao() = rafaelSincronizarNaRevisao(manual = true)

    override fun rafaelCorrigirPeloBotao() = showCorrigirCardDialog()

    // region AnkiDroid Rafael: os 10 ultimos cards respondidos ficam guardados para voltar mesmo depois de sincronizar

    /** ultimos cards respondidos, do mais recente para o mais antigo (fica gravado, vale entre sessoes) */
    private fun rafaelHistorico(): List<Long> =
        sharedPrefs()
            .getString("rafaelHistoricoCards", "")
            .orEmpty()
            .split(",")
            .mapNotNull { it.toLongOrNull() }

    private fun rafaelGuardarNoHistorico(cid: Long) {
        val novo = (listOf(cid) + rafaelHistorico().filter { it != cid }).take(10)
        sharedPrefs().edit().putString("rafaelHistoricoCards", novo.joinToString(",")).apply()
    }

    /**
     * Voltar: com desfazer disponivel, desfaz como sempre. Depois de sincronizar o Anki apaga o desfazer;
     * ai o voltar abre os ultimos cards no visualizador (arrastar para os lados passa entre eles).
     */
    override fun undo(): kotlinx.coroutines.Job {
        if (!colIsOpenUnsafe() || getColUnsafe.undoAvailable() || rafaelHistorico().isEmpty()) return super.undo()
        return launchCatchingTask {
            val existentes = withCol { rafaelHistorico().filter { id -> runCatching { getCard(id) }.isSuccess } }
            if (existentes.isEmpty()) {
                showSnackbar("Nada para voltar", Snackbar.LENGTH_SHORT)
                return@launchCatchingTask
            }
            // do mais antigo ao mais recente, abrindo no mais recente
            val ordem = existentes.reversed()
            showSnackbar(
                "Depois da sincroniza\u00e7\u00e3o n\u00e3o d\u00e1 para desfazer: abrindo os \u00faltimos cards",
                Snackbar.LENGTH_SHORT,
            )
            startActivity(
                com.ichi2.anki.previewer.PreviewerFragment.getIntent(
                    this@Reviewer,
                    com.ichi2.anki.browser
                        .IdsFile(cacheDir, ordem),
                    ordem.size - 1,
                ),
            )
        }
    }

    // endregion

    override fun rafaelAssuntoPeloBotao() = rafaelAbrirAssunto()

    private fun rafaelSincronizarNaRevisao(
        manual: Boolean = false,
        silencioso: Boolean = false,
    ) {
        if (rafaelSincronizando) return
        rafaelSincronizando = true
        launchCatchingTask {
            try {
                rafaelSincronizarAgora(manual, silencioso, obrigatorio = !manual && RafaelBastao.ativo())
            } finally {
                rafaelSincronizando = false
            }
        }
    }

    private suspend fun rafaelSincronizarAgora(
        manual: Boolean,
        silencioso: Boolean,
        obrigatorio: Boolean,
    ) {
        rafaelSyncOk = false
        rafaelSyncMotivo = ""
        run fora@{
            val intervalo = sharedPrefs().getString("rafaelAutoSyncInterval", null)
            // pelo botao (manual) vale sempre; ao voltar para o app, so com a sincronizacao automatica ligada
            val bloqueio =
                when {
                    !isLoggedIn() -> "Fa\u00e7a login no AnkiWeb para sincronizar"
                    !com.ichi2.utils.NetworkUtils.isOnline -> "Sem internet para sincronizar"
                    manual || obrigatorio -> null
                    !Prefs.isAutoSyncEnabled || intervalo == "0" -> ""
                    com.ichi2.anki.sync.MeteredSyncPolicy
                        .shouldBlock() -> ""
                    else -> null
                }
            if (bloqueio != null) {
                rafaelSyncMotivo = bloqueio
                if (manual) showSnackbar(bloqueio, Snackbar.LENGTH_LONG)
                return@fora
            }
            val auth = syncAuth() ?: return@fora
            val status =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { CollectionManager.getBackend().syncStatus(auth) }.getOrNull()
                } ?: run {
                    rafaelSyncMotivo = "o AnkiWeb n\u00e3o respondeu"
                    if (manual) showSnackbar("N\u00e3o foi poss\u00edvel sincronizar agora", Snackbar.LENGTH_LONG)
                    return@fora
                }
            val avisoCompleta = "Sincroniza\u00e7\u00e3o completa necess\u00e1ria: volte \u00e0 lista de baralhos"
            when (status.required) {
                anki.sync.SyncStatusResponse.Required.NORMAL_SYNC -> rafaelDefinirSyncPendente(true)
                anki.sync.SyncStatusResponse.Required.FULL_SYNC -> {
                    rafaelDefinirSyncPendente(true)
                    rafaelSyncMotivo = avisoCompleta
                    showSnackbar(avisoCompleta, Snackbar.LENGTH_LONG)
                    return@fora
                }
                else -> {
                    rafaelDefinirSyncPendente(false)
                    rafaelSyncOk = true
                    RafaelBastao.aposSincronizar()
                    if (manual) showSnackbar("J\u00e1 est\u00e1 sincronizado", Snackbar.LENGTH_SHORT)
                    return@fora
                }
            }
            Timber.i("sync na revisao: iniciando (manual=%b)", manual)
            try {
                val antes = currentCard?.let { it.id to it.mod }
                val resposta =
                    if (silencioso) {
                        withCol { syncCollection(auth, syncMedia = false) }
                    } else {
                        withProgress("Sincronizando\u2026") { withCol { syncCollection(auth, syncMedia = false) } }
                    }
                if (resposta.required != anki.sync.SyncCollectionResponse.ChangesRequired.NO_CHANGES) {
                    rafaelSyncMotivo = avisoCompleta
                    showSnackbar(avisoCompleta, Snackbar.LENGTH_LONG)
                    return@fora
                }
                if (resposta.hasNewEndpoint() && resposta.newEndpoint.isNotEmpty()) {
                    Prefs.currentSyncUri = resposta.newEndpoint
                }
                withCol { _loadScheduler() } // a versao do agendador pode ter mudado
                setLastSyncTimeToNow()
                if (shouldFetchMedia()) {
                    com.ichi2.anki.worker.SyncMediaWorker
                        .start(this@Reviewer, auth)
                }
                // so troca o card da tela se ele mudou em outro aparelho (ex.: ja foi respondido la)
                val depois = antes?.let { a -> withCol { runCatching { getCard(a.first) }.getOrNull() }?.let { it.id to it.mod } }
                if (manual || antes == null || antes != depois) {
                    updateCardAndRedraw()
                    if (!manual &&
                        antes != null
                    ) {
                        showSnackbar("Atualizado com o que voc\u00ea fez em outro aparelho", Snackbar.LENGTH_SHORT)
                    }
                }
                rafaelDefinirSyncPendente(false)
                rafaelSyncOk = true
                RafaelBastao.aposSincronizar()
                if (manual) showSnackbar("Sincronizado", Snackbar.LENGTH_SHORT)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "sync ao voltar para a revisao: falhou")
                rafaelSyncMotivo = e.localizedMessage ?: "erro ao sincronizar"
                RafaelRelatorio.registrar("Sincronizacao na revisao falhou (silencioso=$silencioso)", e)
                if (!silencioso) showSnackbar("N\u00e3o foi poss\u00edvel sincronizar agora", Snackbar.LENGTH_LONG)
            }
        }
    }

    // region AnkiDroid Rafael: bastao entre celular e tablet, trava sem internet e modo "revisao sem internet"

    private var rafaelSyncOk = false
    private var rafaelSyncMotivo = ""
    private var rafaelBastaoConferindo = false
    private var rafaelEngolirGesto = false
    private var rafaelTrava: View? = null
    private var rafaelFaixa: android.widget.TextView? = null

    /** ja conferiu o bastao com sucesso nesta revisao (a tolerancia so vale para quem ja estava revisando) */
    private var rafaelBastaoJaConferiu = false

    /** cards que ainda pode responder depois que a internet caiu no meio da revisao; -1 = sem queda */
    private var rafaelTolerancia = -1

    override fun rafaelRolou(vert: Int) {
        whiteboard?.rolagemY = vert.toFloat()
    }

    override fun rafaelAoResponder() {
        RafaelBastao.registrarResposta()
        rafaelAtualizarFaixa()
        if (rafaelTolerancia > 0) {
            rafaelTolerancia--
            // acabou a folga: tenta de novo e, se continuar sem internet, trava
            if (rafaelTolerancia == 0) rafaelConferirBastao()
        }
    }

    /** depois de 45 s parado, o primeiro toque nao responde nada: primeiro confere o outro aparelho */
    private fun rafaelPrecisaConferir(): Boolean {
        if (rafaelTrava != null || !RafaelBastao.ativo() || RafaelBastao.modoSemInternet) return false
        val agora = System.currentTimeMillis()
        if (agora - rafaelUltimaAtividadeMs < 45_000L) return false
        rafaelUltimaAtividadeMs = agora
        rafaelConferirBastao()
        return true
    }

    // region AnkiDroid Rafael: diagnostico do anel Bluetooth (JX-11): anota no relatorio do site o que cada botao manda.
    // Nao muda nada no comportamento; cada tipo de sinal e anotado uma vez por sessao.

    private val rafaelSinaisVistos = HashSet<String>()
    private var rafaelDiagX = 0f
    private var rafaelDiagY = 0f

    private fun rafaelAnotarSinal(descricao: String) {
        if (descricao.contains("JX-11")) return
        if (rafaelSinaisVistos.size < 80 && rafaelSinaisVistos.add(descricao)) RafaelRelatorio.registrar("Anel: $descricao")
    }

    private fun rafaelDispositivo(ev: android.view.InputEvent): String {
        val d = ev.device
        val externo = if (Build.VERSION.SDK_INT >= 29) d?.isExternal == true else false
        return "disp=\"${d?.name ?: "?"}\" fonte=0x${Integer.toHexString(ev.source)} externo=$externo"
    }

    private fun rafaelDiagToque(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                rafaelDiagX = ev.rawX
                rafaelDiagY = ev.rawY
                rafaelAnotarSinal("toque ${rafaelDispositivo(ev)} ferramenta=${ev.getToolType(0)} botoes=${ev.buttonState}")
            }
            MotionEvent.ACTION_UP -> {
                val d = ev.device
                val externo = if (Build.VERSION.SDK_INT >= 29) d?.isExternal == true else false
                if (externo || !ev.isFromSource(android.view.InputDevice.SOURCE_TOUCHSCREEN)) {
                    val dx = ev.rawX - rafaelDiagX
                    val dy = ev.rawY - rafaelDiagY
                    val direcao =
                        when {
                            kotlin.math.abs(dx) < 30 && kotlin.math.abs(dy) < 30 -> "parado (clique)"
                            kotlin.math.abs(dy) >= kotlin.math.abs(dx) -> if (dy < 0) "para cima" else "para baixo"
                            else -> if (dx < 0) "para a esquerda" else "para a direita"
                        }
                    rafaelAnotarSinal("deslize $direcao em x=${rafaelDiagX.toInt()} y=${rafaelDiagY.toInt()} ${rafaelDispositivo(ev)}")
                }
            }
        }
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_SCROLL) {
            val v = ev.getAxisValue(MotionEvent.AXIS_VSCROLL)
            val h = ev.getAxisValue(MotionEvent.AXIS_HSCROLL)
            rafaelAnotarSinal(
                "rolagem v=${if (v > 0) {
                    "+"
                } else if (v < 0) {
                    "-"
                } else {
                    "0"
                }} h=${if (h > 0) {
                    "+"
                } else if (h < 0) {
                    "-"
                } else {
                    "0"
                }} ${rafaelDispositivo(ev)}",
            )
        } else if (ev.actionMasked != MotionEvent.ACTION_HOVER_MOVE) {
            rafaelAnotarSinal("movimento acao=${ev.actionMasked} ${rafaelDispositivo(ev)}")
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    // endregion

    // region AnkiDroid Rafael: anel Bluetooth JX-11. Cada sinal do anel (tecla, toque ou deslize que ele injeta na tela)
    // vira uma acao escolhida pelo Rafael; na primeira vez que um sinal chega, o app pergunta o que ele faz.

    private var rafaelAnelX = 0f
    private var rafaelAnelY = 0f
    private var rafaelAnelDialogo: AlertDialog? = null
    private var rafaelAnelBrutos = 0
    private var rafaelAnelMovimentos = 0

    private fun rafaelEhAnel(ev: android.view.InputEvent): Boolean = ev.device?.name?.contains("JX-11", ignoreCase = true) == true

    private val rafaelAnelAcoes =
        listOf(
            "resposta_bom" to "Mostrar resposta / responder Bom (3)",
            "resposta_r1" to "Mostrar resposta / responder Errei (1)",
            "resposta_r2" to "Mostrar resposta / responder Dif\u00edcil (2)",
            "resposta_r4" to "Mostrar resposta / responder F\u00e1cil (4)",
            "resposta_caixa" to "Mostrar resposta / abrir a pr\u00f3xima caixa",
            "resposta" to "Só mostrar resposta",
            "r1" to "Responder 1 (Errei)",
            "r2" to "Responder 2 (Difícil)",
            "r3" to "Responder 3 (Bom)",
            "r4" to "Responder 4 (Fácil)",
            "rolar_baixo" to "Rolar para baixo (devagar)",
            "rolar_cima" to "Rolar para cima (devagar)",
            "rolar_caixa_baixo" to "Rolar para baixo e marcar a caixa de baixo",
            "rolar_caixa_cima" to "Rolar para cima e marcar a caixa de cima",
            "caixa_prox" to "Mostrar resposta / ir para a próxima caixa",
            "caixa_ant" to "Mostrar resposta / voltar para a caixa anterior",
            "caixa_abrir" to "Mostrar resposta / abrir e fechar a caixa marcada",
            "desfazer" to "Voltar (desfazer)",
            "sincronizar" to "Sincronizar",
            "pular" to "Pular o card sem responder (ele some por hoje)",
            "nada" to "Nada (ignorar este botão)",
        )

    // Padrao que o Rafael gravou pelo roteiro no tablet em 11/12/2026 (v77) e aprovou: vale de fabrica desde a v78.
    // Em pe e deitado mandam sinais diferentes (o deslize gira com a tela), por isso ha um conjunto para cada posicao.
    private val rafaelAnelPadraoV75 =
        mapOf(
            // aparelho em pe
            "deslize para cima" to "rolar_caixa_baixo", // roda para baixo
            "deslize para baixo" to "rolar_caixa_cima", // roda para cima
            "deslize para a esquerda" to "resposta_bom", // 1 clique para a direita
            "tecla MEDIA_NEXT" to "resposta_r4", // 2 cliques para a direita
            "deslize para a direita" to "resposta_r2", // 1 clique para a esquerda
            "tecla MEDIA_PREVIOUS" to "resposta_r1", // 2 cliques para a esquerda
            "toque no meio" to "caixa_abrir", // 1 clique para baixo
            "2x toque no meio" to "desfazer", // 2 cliques para baixo
            "tecla VOLUME_DOWN" to "pular", // pressionar para a direita
            // aparelho deitado
            "deslize para a esquerda (deitado)" to "rolar_caixa_baixo",
            "deslize para a direita (deitado)" to "rolar_caixa_cima",
            "deslize para baixo (deitado)" to "resposta_bom",
            "tecla MEDIA_NEXT (deitado)" to "resposta_r4",
            "deslize para cima (deitado)" to "resposta_r2",
            "tecla MEDIA_PREVIOUS (deitado)" to "resposta_r1",
            "toque no meio (deitado)" to "caixa_abrir",
            "2x toque no meio (deitado)" to "desfazer",
            "tecla VOLUME_DOWN (deitado)" to "pular",
        )

    private fun rafaelAnelToque(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                rafaelAnelX = ev.rawX
                rafaelAnelY = ev.rawY
                rafaelAnelMovimentos = 0
            }
            MotionEvent.ACTION_UP -> {
                val dx = ev.rawX - rafaelAnelX
                val dy = ev.rawY - rafaelAnelY
                // medidas reais dos primeiros sinais, para ajustar pelo relatorio se precisar
                // a rodinha manda arrastos bem curtos: qualquer movimento de 4 px ja conta como deslize, nao como clique
                val sinal =
                    when {
                        kotlin.math.abs(dx) < 4 && kotlin.math.abs(dy) < 4 ->
                            if (rafaelAnelY < resources.displayMetrics.heightPixels * 0.35f) "toque em cima" else "toque no meio"
                        kotlin.math.abs(dy) >= kotlin.math.abs(dx) -> if (dy < 0) "deslize para cima" else "deslize para baixo"
                        else -> if (dx < 0) "deslize para a esquerda" else "deslize para a direita"
                    }
                // na tela de teste, mostra tambem as medidas do toque (para separar botoes que mandam o mesmo deslize)
                rafaelAnelTeste?.append(
                    "   [x=${rafaelAnelX.toInt()} y=${rafaelAnelY.toInt()} dx=${dx.toInt()} dy=${dy.toInt()} dur=${ev.eventTime - ev.downTime}ms pontos=$rafaelAnelMovimentos]\n",
                )
                rafaelAnelSinal(sinal)
            }
            MotionEvent.ACTION_MOVE -> rafaelAnelMovimentos++
        }
    }

    private val rafaelAnelPendentes = ArrayList<String>()
    private val rafaelAnelJuntar =
        Runnable {
            // giro rapido da rodinha manda o mesmo sinal varias vezes coladas: conta como um so
            // dois toques iguais seguidos (2 cliques para baixo no anel) viram um sinal proprio: "2x toque ..."
            val junto =
                if (rafaelAnelPendentes.size >= 2 && rafaelAnelPendentes.distinct().size == 1 &&
                    rafaelAnelPendentes[0].startsWith("toque")
                ) {
                    "2x " + rafaelAnelPendentes[0]
                } else {
                    rafaelAnelPendentes.distinct().joinToString(" + ")
                }
            rafaelAnelPendentes.clear()
            if (junto.isNotEmpty()) rafaelAnelSinalJunto(junto)
        }

    /**
     * Alguns botoes do anel mandam dois ou tres sinais colados (ex.: deslize + tecla + toque em menos de 50 ms).
     * Os sinais que chegam com menos de 90 ms entre si viram um sinal so, para o botao ter uma unica acao.
     */
    private fun rafaelAnelSinal(sinal: String) {
        rafaelAnelPendentes.add(sinal)
        window.decorView.removeCallbacks(rafaelAnelJuntar)
        // o toque espera um pouco mais, porque o segundo toque dos 2 cliques chega uns 170 ms depois
        window.decorView.postDelayed(rafaelAnelJuntar, if (sinal.startsWith("toque")) 300L else 90L)
    }

    /**
     * O anel tem 2 modos, e cada um manda sinais diferentes para o mesmo botao. No AnkiDroid Rafael so vale o modo 1:
     * no modo 2 o anel nao faz nada. O modo e descoberto pelos sinais que so existem em um deles (e fica guardado).
     */
    private fun rafaelAnelNoModo2(sinal: String): Boolean {
        val antes = sharedPrefs().getBoolean("rafaelAnelModo2", false)
        val modo2 =
            when {
                // botao ja ensinado pelo roteiro vale sempre (no tablet o modo 1 pode mandar outros sinais)
                sharedPrefs().contains("rafaelAnel_$sinal") && (sinal.contains("ZOOM_") || sinal.contains("tecla UNKNOWN")) -> false
                sinal.contains("ZOOM_") || sinal.contains("tecla UNKNOWN") -> true
                sinal.startsWith("deslize para a ") || sinal.contains("VOLUME_") -> false
                else -> antes
            }
        if (modo2 != antes) sharedPrefs().edit().putBoolean("rafaelAnelModo2", modo2).apply()
        return modo2
    }

    private var rafaelAnelAvisoModo2Ms = 0L

    private fun rafaelAnelSinalJunto(puro: String) {
        // com o aparelho deitado o anel pode mandar outros sinais: cada posicao tem o seu padrao
        val bruto = if (rafaelAnelDeitado()) "$puro (deitado)" else puro
        // a tela de teste continua mostrando tudo, nos dois modos (e nao mexe no modo guardado)
        if (rafaelAnelTeste == null && rafaelAnelNoModo2(bruto)) {
            val agora = android.os.SystemClock.uptimeMillis()
            if (agora - rafaelAnelAvisoModo2Ms > 5000) {
                rafaelAnelAvisoModo2Ms = agora
                showSnackbar(
                    "Anel no modo 2 (desligado no Anki). Troque para o modo 1 e d\u00ea 1 clique para o lado.",
                    Snackbar.LENGTH_LONG,
                )
            }
            return
        }
        rafaelAnelEntregar(bruto, bruto)
    }

    private fun rafaelAnelEntregar(
        bruto: String,
        sinal: String,
    ) {
        // tela de teste aberta: so mostra na tela o que chegou, com o intervalo desde o sinal anterior
        rafaelAnelTeste?.let { texto ->
            val agora = android.os.SystemClock.uptimeMillis()
            val intervalo = if (RafaelRelatorio.ultimoSinalDoAnel == 0L) 0L else agora - RafaelRelatorio.ultimoSinalDoAnel
            RafaelRelatorio.ultimoSinalDoAnel = agora
            RafaelRelatorio.sinaisDoAnel++
            texto.append("${RafaelRelatorio.sinaisDoAnel}. $bruto${if (sinal != bruto) "  [modo 2 = $sinal]" else ""}  (+$intervalo ms)\n")
            (texto.parent as? android.widget.ScrollView)?.let { rolagem -> rolagem.post { rolagem.fullScroll(View.FOCUS_DOWN) } }
            rafaelAnelRoteiroRecebeu(sinal)
            return
        }
        if (rafaelAnelDialogo != null || rafaelBastaoConferindo || rafaelTrava != null) return
        // v62 mudou o que conta como clique e como deslize: as escolhas da v61 sao zeradas uma vez
        // v75: o Rafael definiu o padrao dos botoes (11/12/2026). Vale uma vez em cada aparelho, no lugar do que havia;
        // depois disso ele pode trocar qualquer botao pelo menu. Os 3 "pressionar" ficam sem acao: o app pergunta.
        if (!sharedPrefs().getBoolean("rafaelAnelV78", false)) {
            val editor = sharedPrefs().edit()
            sharedPrefs()
                .all.keys
                .filter { it.startsWith("rafaelAnel_") }
                .forEach { editor.remove(it) }
            rafaelAnelPadraoV75.forEach { (botao, acaoPadrao) -> editor.putString("rafaelAnel_$botao", acaoPadrao) }
            editor
                .putBoolean("rafaelAnelV62", true)
                .putBoolean("rafaelAnelV78", true)
                .putBoolean("rafaelAnelV79", true)
                .putBoolean("rafaelAnelV82", true)
                .putBoolean("rafaelAnelJaTeve", true)
                .apply()
        }
        // v79 (pedido do Rafael, 11/12/2026): 1 clique = Bom e 2 cliques = Facil. Em quem ja tinha o padrao gravado,
        // os botoes de Facil e de Bom trocam de lugar uma vez; o resto fica como esta.
        if (!sharedPrefs().getBoolean("rafaelAnelV79", false)) {
            val editor = sharedPrefs().edit()
            sharedPrefs().all.forEach { (chave, valor) ->
                if (chave.startsWith("rafaelAnel_")) {
                    if (valor == "resposta_r4") editor.putString(chave, "resposta_bom")
                    if (valor == "resposta_bom") editor.putString(chave, "resposta_r4")
                }
            }
            editor.putBoolean("rafaelAnelV79", true).apply()
        }
        // v82 (pedido do Rafael, 11/12/2026): pressionar para a direita pula o card. Entra uma vez em quem ja tinha o padrao
        if (!sharedPrefs().getBoolean("rafaelAnelV82", false)) {
            sharedPrefs()
                .edit()
                .putString("rafaelAnel_tecla VOLUME_DOWN", "pular")
                .putString("rafaelAnel_tecla VOLUME_DOWN (deitado)", "pular")
                .putBoolean("rafaelAnelV82", true)
                .apply()
        }
        if (rafaelPrecisaConferir()) return
        rafaelUltimaAtividadeMs = System.currentTimeMillis()
        if (rafaelAnelBuscando) return
        val acao = sharedPrefs().getString("rafaelAnel_$sinal", null)
        if (acao != null) {
            // uma vez por abertura da revisao: guarda no site o padrao deste aparelho, se mudou
            if (!rafaelAnelJaGuardou) {
                rafaelAnelJaGuardou = true
                sharedPrefs().edit().putBoolean("rafaelAnelJaTeve", true).apply()
                RafaelAnelPadrao.salvar()
            }
            rafaelAnelExecutar(acao)
            return
        }
        // aparelho que nunca teve padrao (tablet novo): pega o que o outro aparelho guardou no site
        if (!sharedPrefs().getBoolean("rafaelAnelJaTeve", false) && RafaelAnelPadrao.local().isEmpty()) {
            rafaelAnelBuscando = true
            RafaelAnelPadrao.ler { mapa, origem ->
                rafaelAnelBuscando = false
                if (isFinishing || isDestroyed) return@ler
                val quantos = if (mapa == null) 0 else RafaelAnelPadrao.aplicar(mapa, rafaelAnelAcoes.map { it.first }.toSet())
                if (quantos > 0) {
                    showSnackbar("Anel: padr\u00e3o importado ($quantos bot\u00f5es, de $origem)", Snackbar.LENGTH_LONG)
                    val importada = sharedPrefs().getString("rafaelAnel_$sinal", null)
                    if (importada == null) rafaelAnelPerguntar(sinal) else rafaelAnelExecutar(importada)
                } else {
                    rafaelAnelPerguntar(sinal)
                }
            }
            return
        }
        rafaelAnelPerguntar(sinal)
    }

    private fun rafaelAnelPerguntar(sinal: String) {
        val lista = android.widget.ListView(this)
        lista.adapter =
            android.widget.ArrayAdapter(
                this,
                android.R.layout.simple_list_item_1,
                rafaelAnelAcoes.map { it.second } + "Cancelar (perguntar de novo depois)",
            )
        // o proprio anel injeta toques na tela: aqui so vale o dedo, para o anel nao escolher sozinho
        lista.setOnTouchListener { _, evento -> rafaelEhAnel(evento) }
        val dialogo =
            AlertDialog
                .Builder(this)
                .setTitle("Anel: “$sinal”. O que este botão faz?")
                .setView(lista)
                .setOnDismissListener { rafaelAnelDialogo = null }
                .create()
        dialogo.setCanceledOnTouchOutside(false)
        lista.setOnItemClickListener { _, _, posicao, _ ->
            rafaelAnelAcoes.getOrNull(posicao)?.let { (codigo, nome) ->
                sharedPrefs()
                    .edit()
                    .putString("rafaelAnel_$sinal", codigo)
                    .putBoolean("rafaelAnelJaTeve", true)
                    .apply()
                RafaelAnelPadrao.salvar()
                showSnackbar("Anel: $sinal → $nome", Snackbar.LENGTH_SHORT)
            }
            dialogo.dismiss()
        }
        rafaelAnelDialogo = dialogo
        dialogo.show()
    }

    private var rafaelAnelTeste: android.widget.TextView? = null

    /** Tela de teste: mostra cada sinal do anel na hora; ao fechar, manda a lista para o relatorio */
    private fun rafaelAnelAbrirTeste() {
        if (rafaelAnelTeste != null) return
        val d = resources.displayMetrics.density
        val fundo =
            android.util.TypedValue().let { tv ->
                if (theme.resolveAttribute(android.R.attr.colorBackground, tv, true)) tv.data else android.graphics.Color.BLACK
            }
        val caixa =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(fundo)
                isClickable = true
                elevation = 64 * d
                setPadding((16 * d).toInt(), (48 * d).toInt(), (16 * d).toInt(), (16 * d).toInt())
            }
        val cabecalho =
            android.widget.TextView(this).apply {
                textSize = 20f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        caixa.addView(cabecalho)
        val texto = android.widget.TextView(this).apply { textSize = 15f }
        val rolagem = android.widget.ScrollView(this).apply { addView(texto) }
        caixa.addView(rolagem, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val linha = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        linha.addView(
            android.widget.Button(this).apply {
                text = "Pular este bot\u00e3o"
                isAllCaps = false
                setOnTouchListener { _, evento -> rafaelEhAnel(evento) }
                setOnClickListener {
                    if (rafaelAnelPasso < rafaelAnelRoteiro.size) {
                        window.decorView.removeCallbacks(rafaelAnelAvancar)
                        rafaelAnelPassoRecebeu = false
                        rafaelAnelRoteiroSinais[rafaelAnelPasso] = null
                        rafaelAnelPasso++
                        rafaelAnelMostrarPasso()
                    }
                }
            },
        )
        linha.addView(
            android.widget.Button(this).apply {
                text = "Recome\u00e7ar"
                isAllCaps = false
                setOnTouchListener { _, evento -> rafaelEhAnel(evento) }
                setOnClickListener {
                    window.decorView.removeCallbacks(rafaelAnelAvancar)
                    rafaelAnelPassoRecebeu = false
                    rafaelAnelRoteiroSinais.fill(null)
                    rafaelAnelPasso = 0
                    rafaelAnelMostrarPasso()
                }
            },
        )
        caixa.addView(linha)
        caixa.addView(
            android.widget.Button(this).apply {
                text = "Fechar e enviar"
                isAllCaps = false
                // o anel injeta toques na tela: so o dedo fecha
                setOnTouchListener { _, evento -> rafaelEhAnel(evento) }
                setOnClickListener {
                    val medidas = resources.displayMetrics
                    RafaelRelatorio.registrar(
                        "Teste do anel (${if (rafaelAnelDeitado()) "deitado" else "em pe"}, tela ${medidas.widthPixels}x${medidas.heightPixels}):\n" +
                            texto.text,
                    )
                    window.decorView.removeCallbacks(rafaelAnelAvancar)
                    rafaelAnelCabecalho = null
                    (caixa.parent as? ViewGroup)?.removeView(caixa)
                    rafaelAnelTeste = null
                }
            },
        )
        RafaelRelatorio.sinaisDoAnel = 0
        RafaelRelatorio.ultimoSinalDoAnel = 0L
        addContentView(caixa, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        rafaelAnelTeste = texto
        rafaelAnelCabecalho = cabecalho
        rafaelAnelPassoRecebeu = false
        rafaelAnelRoteiroSinais.fill(null)
        rafaelAnelPasso = 0
        rafaelAnelMostrarPasso()
    }

    // roteiro do teste: o app pede cada botao, na ordem, e ja liga o sinal que chegou a acao do padrao do Rafael.
    // Vale para a posicao em que o aparelho esta (em pe ou deitado): cada posicao tem o seu roteiro.
    private val rafaelAnelRoteiro =
        listOf(
            "RODA PARA BAIXO" to "rolar_caixa_baixo",
            "RODA PARA CIMA" to "rolar_caixa_cima",
            "1 CLIQUE PARA A DIREITA" to "resposta_bom",
            "2 CLIQUES PARA A DIREITA" to "resposta_r4",
            "1 CLIQUE PARA A ESQUERDA" to "resposta_r2",
            "2 CLIQUES PARA A ESQUERDA" to "resposta_r1",
            "1 CLIQUE PARA BAIXO" to "caixa_abrir",
            "2 CLIQUES PARA BAIXO" to "desfazer",
            "PRESSIONAR PARA A DIREITA (segure)" to "pular",
            "PRESSIONAR PARA A ESQUERDA (segure)" to "",
            // "pressionar para baixo" ficou de fora: no anel do Rafael ele desliga o Bluetooth
        )
    private var rafaelAnelCabecalho: android.widget.TextView? = null
    private var rafaelAnelPasso = 0
    private val rafaelAnelRoteiroSinais = arrayOfNulls<String>(11)
    private var rafaelAnelPassoRecebeu = false
    private val rafaelAnelAvancar =
        Runnable {
            rafaelAnelPassoRecebeu = false
            rafaelAnelPasso++
            rafaelAnelMostrarPasso()
        }

    private fun rafaelAnelDeitado() = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    private fun rafaelAnelMostrarPasso() {
        val cabecalho = rafaelAnelCabecalho ?: return
        val posicao = if (rafaelAnelDeitado()) "DEITADO" else "EM P\u00c9"
        if (rafaelAnelPasso < rafaelAnelRoteiro.size) {
            cabecalho.text =
                "Aparelho $posicao \u2014 passo ${rafaelAnelPasso + 1} de ${rafaelAnelRoteiro.size}\n" +
                "Aperte no anel, UMA vez:\n${rafaelAnelRoteiro[rafaelAnelPasso].first}"
        } else if (rafaelAnelPasso == rafaelAnelRoteiro.size) {
            rafaelAnelGravarRoteiro()
        }
    }

    private fun rafaelAnelRoteiroRecebeu(sinal: String) {
        if (rafaelAnelPasso >= rafaelAnelRoteiro.size) return
        if (!rafaelAnelPassoRecebeu) {
            rafaelAnelPassoRecebeu = true
            rafaelAnelRoteiroSinais[rafaelAnelPasso] = sinal
            rafaelAnelCabecalho?.text = "Recebido: $sinal\nSolte o bot\u00e3o e espere\u2026"
        }
        // o passo so avanca depois de 1,5 s sem chegar mais nada (pressionar manda varios sinais)
        window.decorView.removeCallbacks(rafaelAnelAvancar)
        window.decorView.postDelayed(rafaelAnelAvancar, 1500L)
    }

    /** Fim do roteiro: troca o padrao desta posicao (em pe ou deitado) pelo que o anel mandou em cada passo */
    private fun rafaelAnelGravarRoteiro() {
        rafaelAnelPasso = rafaelAnelRoteiro.size + 1
        val deitado = rafaelAnelDeitado()
        val prefs = sharedPrefs()
        val editor = prefs.edit()
        prefs.all.keys
            .filter { it.startsWith("rafaelAnel_") && it.endsWith(" (deitado)") == deitado }
            .forEach { editor.remove(it) }
        val usados = HashMap<String, String>()
        val nomes = rafaelAnelAcoes.toMap()
        val resumo = StringBuilder()
        var avisos = 0
        rafaelAnelRoteiro.forEachIndexed { i, (botao, acao) ->
            val sinal = rafaelAnelRoteiroSinais[i]
            when {
                sinal == null -> resumo.append("$botao: pulado\n")
                usados.containsKey(sinal) -> {
                    avisos++
                    resumo.append("\u26a0 $botao = $sinal: MESMO sinal de ${usados[sinal]}, n\u00e3o d\u00e1 para separar\n")
                }
                else -> {
                    usados[sinal] = botao
                    if (acao.isNotEmpty()) editor.putString("rafaelAnel_$sinal", acao)
                    resumo.append("$botao = $sinal \u2192 ${if (acao.isEmpty()) "(o app pergunta)" else nomes[acao]}\n")
                }
            }
        }
        editor
            .putBoolean("rafaelAnelV62", true)
            .putBoolean("rafaelAnelV78", true)
            .putBoolean("rafaelAnelV79", true)
            .putBoolean("rafaelAnelV82", true)
            .putBoolean("rafaelAnelJaTeve", true)
            .putBoolean("rafaelAnelModo2", false)
            .apply()
        rafaelAnelCabecalho?.text =
            "PRONTO: padr\u00e3o gravado para o aparelho ${if (deitado) "DEITADO" else "EM P\u00c9"}" +
            (if (avisos > 0) " ($avisos bot\u00f5es repetidos, veja abaixo)" else "") + ".\nToque em Fechar e enviar."
        rafaelAnelTeste?.append("\n--- ROTEIRO ---\n$resumo")
        (rafaelAnelTeste?.parent as? android.widget.ScrollView)?.let { rolagem -> rolagem.post { rolagem.fullScroll(View.FOCUS_DOWN) } }
    }

    /** Lista o que cada sinal do anel faz hoje; tocar em um apaga so aquela escolha (o app pergunta de novo no proximo aperto) */
    private fun rafaelAnelReconfigurar() {
        val prefs = sharedPrefs()
        val sinais =
            prefs.all.keys
                .filter { it.startsWith("rafaelAnel_") }
                .sorted()
        val nomes = rafaelAnelAcoes.toMap()
        val linhas =
            sinais.map { chave -> chave.removePrefix("rafaelAnel_") + "\n\u2192 " + (nomes[prefs.getString(chave, "")] ?: "?") } +
                listOf(
                    "IMPORTAR o padr\u00e3o guardado no site (do outro aparelho)",
                    "GUARDAR no site o padr\u00e3o deste aparelho",
                    "ZERAR TODOS os bot\u00f5es",
                )
        val lista = android.widget.ListView(this)
        lista.adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_list_item_1, linhas)
        lista.setOnTouchListener { _, evento -> rafaelEhAnel(evento) }
        val dialogo =
            AlertDialog
                .Builder(this)
                .setTitle("Anel: toque no bot\u00e3o que quer escolher de novo")
                .setView(lista)
                .setOnDismissListener { rafaelAnelDialogo = null }
                .create()
        lista.setOnItemClickListener { _, _, posicao, _ ->
            if (posicao == sinais.size || posicao == sinais.size + 1) {
                dialogo.dismiss()
                if (posicao == sinais.size) rafaelAnelImportar() else rafaelAnelGuardarAgora()
                return@setOnItemClickListener
            }
            val editor = prefs.edit()
            val chave = sinais.getOrNull(posicao)
            if (chave != null) {
                editor.remove(chave)
                showSnackbar("Aperte esse bot\u00e3o do anel para escolher a nova a\u00e7\u00e3o", Snackbar.LENGTH_LONG)
            } else {
                sinais.forEach { editor.remove(it) }
                showSnackbar("Anel zerado: aperte cada bot\u00e3o do anel para escolher o que ele faz", Snackbar.LENGTH_LONG)
            }
            editor.apply()
            dialogo.dismiss()
        }
        rafaelAnelDialogo = dialogo
        dialogo.show()
    }

    private var rafaelAnelBuscando = false
    private var rafaelAnelJaGuardou = false

    /** Troca o padrao deste aparelho pelo que esta guardado no site */
    private fun rafaelAnelImportar() {
        showSnackbar("Anel: buscando o padr\u00e3o no site\u2026", Snackbar.LENGTH_SHORT)
        RafaelAnelPadrao.ler { mapa, origem ->
            if (isFinishing || isDestroyed) return@ler
            val quantos = if (mapa == null) -1 else RafaelAnelPadrao.aplicar(mapa, rafaelAnelAcoes.map { it.first }.toSet())
            showSnackbar(
                when {
                    quantos < 0 -> "Anel: n\u00e3o consegui falar com o site (sem internet?)"
                    quantos == 0 -> "Anel: ainda n\u00e3o h\u00e1 padr\u00e3o guardado no site"
                    else -> "Anel: padr\u00e3o importado ($quantos bot\u00f5es, de $origem)"
                },
                Snackbar.LENGTH_LONG,
            )
        }
    }

    private fun rafaelAnelGuardarAgora() {
        if (RafaelAnelPadrao.local().isEmpty()) {
            showSnackbar("Anel: este aparelho ainda n\u00e3o tem bot\u00f5es escolhidos", Snackbar.LENGTH_LONG)
            return
        }
        RafaelAnelPadrao.salvar(forcar = true) { ok ->
            if (isFinishing || isDestroyed) return@salvar
            showSnackbar(
                if (ok) "Anel: padr\u00e3o guardado no site" else "Anel: n\u00e3o consegui guardar (sem internet?)",
                Snackbar.LENGTH_LONG,
            )
        }
    }

    private fun rafaelAnelCaixa(
        comando: String,
        retorno: ((String) -> Unit)? = null,
    ) {
        webView?.evaluateJavascript(
            """
            (function () {
                var l = Array.prototype.filter.call(document.querySelectorAll('summary'), function (s) { return s.getClientRects().length > 0; });
                var a = window.__rcx;
                function marcar(s) {
                    if (a) { a.style.outline = ''; }
                    a = window.__rcx = s;
                    s.style.outline = '3px solid #4fc3f7';
                    s.style.outlineOffset = '3px';
                }
                function naTela(s) { var r = s.getBoundingClientRect(); return r.top >= 0 && r.bottom <= window.innerHeight; }
                function primeiraNaTela(dir) {
                    for (var k = 0; k < l.length; k++) { var s = l[dir > 0 ? k : l.length - 1 - k]; if (naTela(s)) { return s; } }
                    return null;
                }
                // roda do anel: se a caixa seguinte ja esta na tela, so marca; senao rola a tela e marca a caixa que aparecer
                function rolar(dir) {
                    var i = a ? l.indexOf(a) : -1, p = null;
                    if (i >= 0 && naTela(a)) { p = l[i + dir]; if (p && !naTela(p)) { p = null; } }
                    else { p = primeiraNaTela(dir); }
                    if (p) { marcar(p); return; }
                    window.scrollBy({ top: dir * window.innerHeight * 0.3, behavior: 'smooth' });
                    setTimeout(function () {
                        var m = window.__rcx;
                        if (m && l.indexOf(m) >= 0 && naTela(m)) { return; }
                        var q = primeiraNaTela(dir);
                        if (q) { a = m; marcar(q); }
                    }, 380);
                }
                function ir(s) {
                    marcar(s);
                    window.scrollTo({ top: Math.max(0, s.getBoundingClientRect().top + window.scrollY - window.innerHeight * 0.2), behavior: 'smooth' });
                }
                function mover(dir) {
                    var i = a ? l.indexOf(a) : -1, p = null;
                    if (i < 0) {
                        for (var k = 0; k < l.length; k++) {
                            var s = l[dir > 0 ? k : l.length - 1 - k], r = s.getBoundingClientRect();
                            if (dir > 0 ? r.top >= 0 : r.top < window.innerHeight * 0.5) { p = s; break; }
                        }
                    } else { p = l[i + dir] || null; }
                    if (p) { ir(p); } else { window.scrollBy({ top: dir * window.innerHeight * 0.4, behavior: 'smooth' }); }
                }
                var c = '$comando';
                if (c === 'enter') {
                    // Enter do teclado: sem caixa no card (ou digitando) devolve 0 e o app faz o Enter normal
                    var ae = document.activeElement;
                    if (!l.length || (ae && (ae.tagName === 'INPUT' || ae.tagName === 'TEXTAREA'))) { return '0'; }
                    var d = (a && l.indexOf(a) >= 0 && a.parentElement && a.parentElement.tagName === 'DETAILS') ? a.parentElement : null;
                    if (!d) { mover(1); }
                    else if (!d.open) { d.open = true; }
                    else {
                        // fecha a caixa e pula para a proxima (as caixas de dentro dela somem da lista)
                        d.open = false;
                        l = l.filter(function (s) { return s.getClientRects().length > 0; });
                        mover(1);
                    }
                    return '1';
                }
                if (c === 'rolar_prox') { rolar(1); }
                else if (c === 'rolar_ant') { rolar(-1); }
                else if (c === 'prox') { mover(1); }
                else if (c === 'ant') { mover(-1); }
                else if (c === 'seguir') {
                    if (a && l.indexOf(a) >= 0 && a.parentElement && a.parentElement.tagName === 'DETAILS' && !a.parentElement.open) {
                        a.parentElement.open = true;
                    } else {
                        var antes = a;
                        mover(1);
                        if (a && a !== antes && a.parentElement && a.parentElement.tagName === 'DETAILS') { a.parentElement.open = true; }
                    }
                }
                else if (a && l.indexOf(a) >= 0 && a.parentElement && a.parentElement.tagName === 'DETAILS') { a.parentElement.open = !a.parentElement.open; }
                else { mover(1); }
            })();
            """.trimIndent(),
            retorno?.let { devolve -> android.webkit.ValueCallback<String> { valor -> devolve(valor ?: "") } },
        )
    }

    /** O card na tela e de certo/errado do site (tipo de nota "Certo/Errado (Concurso)", so com Errei e Facil)? */
    private fun rafaelCardCertoErrado(): Boolean =
        try {
            currentCard
                ?.note(getColUnsafe)
                ?.notetype
                ?.name
                ?.startsWith(RafaelCeActivity.TIPO) == true
        } catch (e: Exception) {
            false
        }

    private fun rafaelAnelExecutar(acaoEscolhida: String) {
        // v83: no certo/errado so existem Errei e Facil. Entao o botao de Bom vale Facil e o de Dificil vale Errei
        // (1 clique para a direita = Facil, 1 clique para a esquerda = Errei). Nos outros cards nada muda.
        val acao =
            if (rafaelCardCertoErrado()) {
                when (acaoEscolhida) {
                    "resposta_bom" -> "resposta_r4"
                    "resposta_r2" -> "resposta_r1"
                    "r3" -> "r4"
                    "r2" -> "r1"
                    else -> acaoEscolhida
                }
            } else {
                acaoEscolhida
            }
        when (acao) {
            "resposta_bom" -> executeCommand(if (isDisplayingAnswer) ViewerCommand.ANSWER_GOOD else ViewerCommand.SHOW_ANSWER, null)
            "resposta_r1" -> executeCommand(if (isDisplayingAnswer) ViewerCommand.ANSWER_AGAIN else ViewerCommand.SHOW_ANSWER, null)
            "resposta_r2" -> executeCommand(if (isDisplayingAnswer) ViewerCommand.ANSWER_HARD else ViewerCommand.SHOW_ANSWER, null)
            "resposta_r4" -> executeCommand(if (isDisplayingAnswer) ViewerCommand.ANSWER_EASY else ViewerCommand.SHOW_ANSWER, null)
            "resposta_caixa" -> if (isDisplayingAnswer) rafaelAnelCaixa("seguir") else executeCommand(ViewerCommand.SHOW_ANSWER, null)
            "resposta" -> executeCommand(ViewerCommand.SHOW_ANSWER, null)
            "r1" -> executeCommand(ViewerCommand.ANSWER_AGAIN, null)
            "r2" -> executeCommand(ViewerCommand.ANSWER_HARD, null)
            "r3" -> executeCommand(ViewerCommand.ANSWER_GOOD, null)
            "r4" -> executeCommand(ViewerCommand.ANSWER_EASY, null)
            "rolar_baixo" -> webView?.evaluateJavascript("window.scrollBy({top:window.innerHeight*0.3,behavior:'smooth'})", null)
            "rolar_cima" -> webView?.evaluateJavascript("window.scrollBy({top:-window.innerHeight*0.3,behavior:'smooth'})", null)
            "rolar_caixa_baixo" -> rafaelAnelCaixa("rolar_prox")
            "rolar_caixa_cima" -> rafaelAnelCaixa("rolar_ant")
            // na pergunta, os botoes das caixas mostram a resposta; na resposta, mexem nas caixas
            "caixa_prox" -> if (isDisplayingAnswer) rafaelAnelCaixa("prox") else executeCommand(ViewerCommand.SHOW_ANSWER, null)
            "caixa_ant" -> if (isDisplayingAnswer) rafaelAnelCaixa("ant") else executeCommand(ViewerCommand.SHOW_ANSWER, null)
            "caixa_abrir" -> if (isDisplayingAnswer) rafaelAnelCaixa("abrir") else executeCommand(ViewerCommand.SHOW_ANSWER, null)
            // v81: pular o card sem responder (enterra o card: ele some por hoje e nada e registrado)
            "pular" -> executeCommand(ViewerCommand.BURY_CARD, null)
            "desfazer" -> undo()
            "sincronizar" -> rafaelSincronizarNaRevisao(manual = true)
        }
    }

    // endregion
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val acao = ev.actionMasked
        rafaelDiagToque(ev)
        if (rafaelEhAnel(ev)) {
            // o anel nao mexe na tela diretamente: cada toque/deslize dele vira a acao escolhida
            rafaelAnelToque(ev)
            return true
        }
        if (rafaelEngolirGesto && acao != MotionEvent.ACTION_DOWN) {
            if (acao == MotionEvent.ACTION_UP || acao == MotionEvent.ACTION_CANCEL) rafaelEngolirGesto = false
            return true
        }
        rafaelEngolirGesto = false
        if (rafaelBastaoConferindo && rafaelTrava == null) return true
        if (acao == MotionEvent.ACTION_DOWN && rafaelPrecisaConferir()) {
            rafaelEngolirGesto = true
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            rafaelAnotarSinal("tecla ${KeyEvent.keyCodeToString(event.keyCode)} ${rafaelDispositivo(event)}")
        }
        if (rafaelEhAnel(event)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                rafaelAnelSinal("tecla " + KeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_"))
            }
            return true
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        if (rafaelBastaoConferindo || rafaelTrava != null) return true
        if (event.action == KeyEvent.ACTION_DOWN && rafaelPrecisaConferir()) return true
        if (rafaelTeclaDasCaixas(event)) return true
        return super.dispatchKeyEvent(event)
    }

    /**
     * v85: teclado ou controle comum (nao o anel). Seta para baixo/cima marca as caixas recolhiveis (e rola a tela);
     * Enter abre a caixa marcada e, apertado de novo, fecha e pula para a proxima.
     * Em card sem caixa, o Enter continua mostrando a resposta / respondendo Bom.
     */
    private fun rafaelTeclaDasCaixas(event: KeyEvent): Boolean {
        val codigo = event.keyCode
        val seta = codigo == KeyEvent.KEYCODE_DPAD_DOWN || codigo == KeyEvent.KEYCODE_DPAD_UP
        val enter =
            codigo == KeyEvent.KEYCODE_ENTER || codigo == KeyEvent.KEYCODE_NUMPAD_ENTER || codigo == KeyEvent.KEYCODE_DPAD_CENTER
        if (!seta && !enter) return false
        if (rafaelAnelDialogo != null || rafaelAnelTeste != null) return false
        if (currentFocus is android.widget.EditText) return false
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        if (event.action != KeyEvent.ACTION_DOWN) return true
        if (seta) {
            rafaelAnelCaixa(if (codigo == KeyEvent.KEYCODE_DPAD_DOWN) "rolar_prox" else "rolar_ant")
            return true
        }
        if (event.repeatCount > 0) return true
        rafaelAnelCaixa("enter") { resposta ->
            if (!resposta.contains("1")) {
                executeCommand(if (isDisplayingAnswer) ViewerCommand.ANSWER_GOOD else ViewerCommand.SHOW_ANSWER, null)
            }
        }
        return true
    }

    private fun rafaelConferirBastao(forcar: Boolean = false) {
        if (rafaelBastaoConferindo) return
        rafaelBastaoConferindo = true
        launchCatchingTask {
            try {
                rafaelConferirBastaoAgora(forcar)
            } finally {
                rafaelBastaoConferindo = false
                rafaelUltimaAtividadeMs = System.currentTimeMillis()
            }
        }
    }

    private suspend fun rafaelConferirBastaoAgora(forcar: Boolean) {
        if (RafaelBastao.modoSemInternet) {
            if (com.ichi2.utils.NetworkUtils.isOnline) rafaelSairDoModoSemInternet()
            rafaelAtualizarFaixa()
            return
        }
        val resposta = RafaelBastao.chamar("pegar", forcar)
        if (resposta == null && rafaelBastaoJaConferiu && rafaelTolerancia != 0) {
            // a internet caiu no meio da revisao: deixa responder mais 5 cards antes de travar (oscilacao do 4G)
            if (rafaelTolerancia < 0) rafaelTolerancia = 5
            showSnackbar(
                "Sem internet: mais $rafaelTolerancia ${if (rafaelTolerancia == 1) "card" else "cards"} antes de a revis\u00e3o travar",
                Snackbar.LENGTH_SHORT,
            )
            return
        }
        if (resposta == null) {
            rafaelMostrarTrava(
                "Sem internet — revisão travada para não bagunçar a sincronização.",
                continuar = false,
            )
            return
        }
        if (!resposta.ok) {
            if (resposta.motivo == "nao_enviado") {
                val outro = resposta.dono
                rafaelMostrarTrava(
                    if (resposta.semInternet) {
                        "O $outro está em modo sem internet, com respostas a caminho. Abra o $outro com internet para enviar."
                    } else {
                        "O $outro ainda tem respostas não enviadas. Abra o $outro para enviar."
                    },
                    continuar = true,
                )
            } else {
                rafaelMostrarTrava("O site não liberou a revisão (${resposta.motivo}).", continuar = false)
            }
            return
        }
        rafaelSincronizarAgora(manual = false, silencioso = false, obrigatorio = true)
        if (!rafaelSyncOk) {
            rafaelMostrarTrava("Revisão travada: não foi possível sincronizar ($rafaelSyncMotivo).", continuar = false)
            return
        }
        rafaelEsconderTrava()
        rafaelBastaoJaConferiu = true
        rafaelTolerancia = -1
        if (resposta.mudou) showSnackbar("Atualizado com o que você fez no ${resposta.de}", Snackbar.LENGTH_SHORT)
    }

    private suspend fun rafaelSairDoModoSemInternet() {
        val antes = RafaelBastao.chamar("ler") ?: return
        val eu = RafaelBastao.aparelho()
        val outroUsou =
            antes.dono != eu && antes.dono != "nenhum" &&
                antes.ultimaResposta * 1000L >= RafaelBastao.semInternetDesdeMs - 60_000L
        rafaelSincronizarAgora(manual = false, silencioso = false, obrigatorio = true)
        if (!rafaelSyncOk) {
            showSnackbar("Ainda não deu para enviar ($rafaelSyncMotivo)", Snackbar.LENGTH_LONG)
            return
        }
        RafaelBastao.chamar("pegar", forcar = true)
        RafaelBastao.sairSemInternet()
        RafaelBastao.soltar()
        rafaelEsconderTrava()
        showSnackbar(
            if (outroUsou) {
                "Respostas enviadas. O ${antes.dono} revisou nesse intervalo: pode ter havido revisão repetida."
            } else {
                "Internet de volta: respostas enviadas."
            },
            Snackbar.LENGTH_LONG,
        )
    }

    private fun rafaelEsconderTrava() {
        rafaelTrava?.let { (it.parent as? ViewGroup)?.removeView(it) }
        rafaelTrava = null
    }

    private fun rafaelMostrarTrava(
        texto: String,
        continuar: Boolean,
    ) {
        RafaelRelatorio.registrar("Trava da revisao: $texto")
        rafaelEsconderTrava()
        val d = resources.displayMetrics.density
        val fundo =
            android.util.TypedValue().let { tv ->
                if (theme.resolveAttribute(android.R.attr.colorBackground, tv, true)) tv.data else android.graphics.Color.BLACK
            }
        val caixa =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setBackgroundColor(fundo)
                isClickable = true
                elevation = 64 * d
                setPadding((24 * d).toInt(), (24 * d).toInt(), (24 * d).toInt(), (24 * d).toInt())
            }
        caixa.addView(
            android.widget.TextView(this).apply {
                text = texto
                textSize = 18f
                gravity = android.view.Gravity.CENTER
                setPadding(0, 0, 0, (20 * d).toInt())
            },
        )

        fun botao(
            rotulo: String,
            aoTocar: () -> Unit,
        ) {
            caixa.addView(
                android.widget.Button(this).apply {
                    text = rotulo
                    isAllCaps = false
                    setOnClickListener { aoTocar() }
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = (8 * d).toInt()
                },
            )
        }
        botao("Tentar de novo") { rafaelConferirBastao() }
        if (continuar) {
            botao("Continuar mesmo assim") { rafaelConferirBastao(forcar = true) }
        } else {
            botao("Revisão sem internet") { rafaelPedirRevisaoSemInternet() }
        }
        addContentView(caixa, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        rafaelTrava = caixa
    }

    private fun rafaelPedirRevisaoSemInternet() {
        androidx.appcompat.app.AlertDialog
            .Builder(this)
            .setMessage("Você vai revisar sem internet. Não estude no outro aparelho até este enviar.")
            .setPositiveButton("Revisar sem internet") { _, _ ->
                launchCatchingTask {
                    // se ainda houver conexao (ex.: antes de embarcar), avisa o outro aparelho que ha respostas a caminho
                    RafaelBastao.chamar("offline")
                    RafaelBastao.entrarSemInternet()
                    rafaelEsconderTrava()
                    rafaelAtualizarFaixa()
                }
            }.setNegativeButton("Cancelar", null)
            .show()
    }

    /** marca visivel do modo sem internet, com a contagem de respostas a enviar */
    private fun rafaelAtualizarFaixa() {
        if (!RafaelBastao.modoSemInternet) {
            rafaelFaixa?.let { (it.parent as? ViewGroup)?.removeView(it) }
            rafaelFaixa = null
            return
        }
        val faixa =
            rafaelFaixa ?: android.widget.TextView(this).also { nova ->
                val d = resources.displayMetrics.density
                nova.textSize = 12f
                nova.setTextColor(android.graphics.Color.BLACK)
                nova.setBackgroundColor(0xFFFFC107.toInt())
                nova.setPadding((10 * d).toInt(), (2 * d).toInt(), (10 * d).toInt(), (2 * d).toInt())
                nova.elevation = 32 * d
                addContentView(
                    nova,
                    android.widget.FrameLayout
                        .LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL,
                        ).apply { bottomMargin = (28 * d).toInt() },
                )
                rafaelFaixa = nova
            }
        val n = RafaelBastao.respostasSemInternet
        faixa.text = "sem internet — $n ${if (n == 1) "resposta" else "respostas"} para enviar"
    }

    // endregion

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        previousCardId?.let { outState.putLong(KEY_PREVIOUS_CARD_ID, it) }
    }

    protected val flagToDisplay: Flag
        get() {
            return FlagToDisplay(
                currentCard!!.flag,
                actionButtons.findMenuItem(ActionButtons.RES_FLAG)?.isActionButton ?: true,
                prefFullscreenReview,
            ).get()
        }

    override fun recreateWebView() {
        super.recreateWebView()
        setRenderWorkaround(this)
    }

    @NeedsTest("is hidden if marked is on app bar")
    @NeedsTest("is not hidden if marked is not on app bar")
    @NeedsTest("is not hidden if marked is on app bar and fullscreen is enabled")
    override fun shouldDisplayMark(): Boolean {
        val markValue = super.shouldDisplayMark()
        if (!markValue) {
            return false
        }

        // If we don't know: assume it's not shown
        val shownAsToolbarButton = actionButtons.findMenuItem(ActionButtons.RES_MARK)?.isActionButton == true
        return !shownAsToolbarButton || prefFullscreenReview
    }

    protected open fun onMark(card: Card?) {
        if (card == null) {
            return
        }
        launchCatchingTask {
            toggleMark(card.note(getColUnsafe), handler = this@Reviewer)
            refreshActionBar()
            onMarkChanged()
        }
    }

    private fun onMarkChanged() {
        if (currentCard == null) {
            return
        }
        cardMarker!!.displayMark(shouldDisplayMark())
    }

    protected open fun onFlag(
        card: Card?,
        flag: Flag,
    ) {
        if (card == null) {
            return
        }
        launchCatchingTask {
            card.setUserFlag(flag.code)
            undoableOp(this@Reviewer) {
                setUserFlagForCards(listOf(card.id), flag)
            }
            refreshActionBar()
            onFlagChanged()
        }
    }

    private fun onFlagChanged() {
        if (currentCard == null) {
            return
        }
        cardMarker!!.displayFlag(flagToDisplay)
    }

    private fun selectDeckFromExtra() {
        val extras = intent.extras
        if (extras == null || !extras.containsKey(EXTRA_DECK_ID)) {
            // deckId is not set, load default
            return
        }
        val did = extras.getLong(EXTRA_DECK_ID, Long.MIN_VALUE)
        Timber.d("selectDeckFromExtra() with deckId = %d", did)

        // deckId does not exist, load default
        if (getColUnsafe.decks.getLegacy(did) == null) {
            Timber.w("selectDeckFromExtra() deckId '%d' doesn't exist", did)
            return
        }
        // Select the deck
        getColUnsafe.decks.select(did)
    }

    override fun getContentViewAttr(fullscreenMode: FullScreenMode): Int =
        when (fullscreenMode) {
            FullScreenMode.BUTTONS_ONLY -> R.layout.activity_reviewer_fullscreen
            FullScreenMode.FULLSCREEN_ALL_GONE -> R.layout.activity_reviewer_fullscreen_noanswers
            FullScreenMode.BUTTONS_AND_MENU -> R.layout.activity_reviewer
        }

    // insets are handled manually: see setupEdgeToEdge()
    public override fun fitsSystemWindows(): Boolean = false

    /**
     * Enables edge-to-edge and applies insets so no content is occluded by the system bars.
     */
    private fun setupEdgeToEdge() {
        val answerButtonsPosition =
            sharedPrefs().getString(getString(R.string.answer_buttons_position_preference), "bottom")
        val answerButtonsAtBottom = answerButtonsPosition == "bottom"
        val immersive = fullscreenMode.isFullScreenReview()
        enableEdgeToEdge(
            // the status bar sits over the app bar, which is dark in every theme except E-Ink
            statusBarStyle =
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) {
                    currentTheme != DayTheme.EINK
                },
            navigationBarStyle =
                if (answerButtonsAtBottom) {
                    // The answer area is `showAnswerColor` (dark) in every theme.
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else if (immersive) {
                    // use a translucent scrim if there are no answer buttons
                    // auto() draws nothing over gesture navigation, so use dark/light.
                    if (Themes.isNightTheme) {
                        SystemBarStyle.dark(EDGE_TO_EDGE_DARK_SCRIM)
                    } else {
                        SystemBarStyle.light(EDGE_TO_EDGE_LIGHT_SCRIM, EDGE_TO_EDGE_DARK_SCRIM)
                    }
                } else {
                    // the navigation bar sits over an empty window-background strip below the
                    // card. The dark scrim is only used below API 26, where light navigation
                    // icons are unsupported
                    SystemBarStyle.auto(Color.TRANSPARENT, EDGE_TO_EDGE_DARK_SCRIM) {
                        Themes.isNightTheme
                    }
                },
        )

        // systemBars handles the 3-button nav bar
        fun WindowInsetsCompat.bars() = getInsets(systemBars() or displayCutout())

        val zero: (WindowInsetsCompat) -> Int = { 0 }
        val topBars: (WindowInsetsCompat) -> Int = { it.bars().top }
        val bottomBars: (WindowInsetsCompat) -> Int = { it.bars().bottom }
        val bottomBarsAndKeyboard: (WindowInsetsCompat) -> Int = {
            it.getInsets(systemBars() or displayCutout() or ime()).bottom
        }
        // the bars' regions and the keyboard, with the bars' regions still reported (by
        // the stable insets) while the bars are hidden
        val stableBottomBarsAndKeyboard: (WindowInsetsCompat) -> Int = {
            maxOf(
                it.getInsetsIgnoringVisibility(systemBars() or displayCutout()).bottom,
                it.getInsets(ime()).bottom,
            )
        }

        // 3 button nav: when hidden, the 'show answer' button should be
        // at the same position it would be with a gesture nav, to save screen space.
        val bottomStrip = GESTURE_BAR_HEIGHT.toPx(this)
        val bottomStripOrBars: (WindowInsetsCompat) -> Int = {
            maxOf(
                bottomBarsAndKeyboard(it),
                minOf(it.getInsetsIgnoringVisibility(systemBars() or displayCutout()).bottom, bottomStrip),
            )
        }

        // Exactly one view is bottom-most and absorbs the bottom inset:
        // 'bottom' => the answer area.
        // 'top' => the card and its overlays.
        // 'none' => type the answer + ime
        val cardBottom = if (answerButtonsPosition in setOf("top", "right", "left", "float_v", "float_h")) bottomBars else zero
        val bottomAreaBottom =
            when (answerButtonsPosition) {
                "none" -> bottomBarsAndKeyboard
                "right", "left" -> bottomBars
                else -> zero
            }
        val whiteboardPaletteBottom = if (answerButtonsAtBottom) zero else bottomBars
        val answerAreaBottom =
            when {
                !answerButtonsAtBottom -> zero
                fullscreenMode == FullScreenMode.FULLSCREEN_ALL_GONE -> stableBottomBarsAndKeyboard
                immersive -> bottomStripOrBars
                else -> bottomBarsAndKeyboard
            }

        /**
         * Pads [view]'s content past the side insets and, per [top] and [bottom], those
         * insets; `null` leaves that padding untouched.
         */
        fun clearInsets(
            view: View,
            basePadding: Int = 0,
            top: ((WindowInsetsCompat) -> Int)? = null,
            bottom: ((WindowInsetsCompat) -> Int)? = null,
        ) {
            ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
                val bars = insets.bars()
                v.updatePadding(
                    left = basePadding + bars.left,
                    top = top?.invoke(insets) ?: v.paddingTop,
                    right = basePadding + bars.right,
                    bottom = bottom?.invoke(insets) ?: v.paddingBottom,
                )
                insets
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.toolbar_container)) { container, insets ->
            val bars = insets.bars()
            container.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            if (answerButtonsAtBottom && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // SystemBarStyle.dark suits a bottom bar over the dark answer area, but a
                // side bar sits over the window background, where light icons would be
                // unreadable in day themes: have the system draw its contrasting scrim there
                val nav = insets.getInsets(navigationBars())
                window.isNavigationBarContrastEnforced = nav.left > 0 || nav.right > 0
            }
            insets
        }
        findViewById<View>(R.id.top_bar).also { topBar ->
            // in BUTTONS_ONLY, the counts bar sits at the top of the window
            val baseTopPadding = topBar.paddingTop
            // top padding is added to stop the counts appearing inside rounded corners
            // TODO: left padding could be used; but this screen is deprecated
            val topBarTop: (WindowInsetsCompat) -> Int = {
                baseTopPadding + it.getInsetsIgnoringVisibility(systemBars() or displayCutout()).top
            }
            clearInsets(
                topBar,
                basePadding = resources.getDimensionPixelSize(R.dimen.side_margin),
                top = if (fullscreenMode == FullScreenMode.BUTTONS_ONLY) topBarTop else null,
            )
        }

        val contentAtWindowTop =
            when (fullscreenMode) {
                FullScreenMode.FULLSCREEN_ALL_GONE -> true
                FullScreenMode.BUTTONS_ONLY -> !prefShowTopbar
                FullScreenMode.BUTTONS_AND_MENU -> false
            }
        val contentTop = if (contentAtWindowTop) topBars else null
        // side insets only. The card is laid out below this (usually empty) wrap_content
        // layer and clears the top inset itself: top padding here would give the layer
        // phantom height, doubling the gap above the card
        clearInsets(micToolBarLayer)
        // the card and its overlays reach the bottom of the screen when the answer buttons
        // are shown above them
        clearInsets(findViewById(R.id.flashcard), top = contentTop, bottom = cardBottom)
        // Touches are forwarded to the WebView in the touch layer's coordinates.
        // So the layer insets need to match the WebView
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.touch_layer)) { view, insets ->
            val bars = insets.bars()
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                updateMargins(
                    left = bars.left,
                    top = contentTop?.invoke(insets) ?: 0,
                    right = bars.right,
                    bottom = cardBottom(insets),
                )
            }
            insets
        }
        clearInsets(findViewById(R.id.whiteboard), top = contentTop, bottom = cardBottom)

        clearInsets(colorPalette, bottom = whiteboardPaletteBottom)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.bottom_area_layout)) { bottomArea, insets ->
            bottomArea.updatePadding(bottom = bottomAreaBottom(insets))
            insets
        }

        findViewById<View>(R.id.answer_field).also { answerField ->
            clearInsets(answerField, basePadding = answerField.paddingLeft)
        }

        val answerArea = findViewById<ViewGroup>(R.id.answer_options_layout)
        answerArea.setBackgroundColor(MaterialColors.getColor(this, R.attr.showAnswerColor, 0))
        // The bottom inset is painted showAnswerColor by the background, extending the
        // answer area's color underneath the navigation bar - or, in immersive review,
        // down to the screen edge
        val answerAreaBottomHeld =
            if (immersive) resetInsetsWhenFadeEnds(answerArea, answerAreaBottom) else answerAreaBottom
        clearInsets(answerArea, bottom = answerAreaBottomHeld)
        extendAnswerButtonsIntoInsets(answerArea)

        syncControlsWithSystemBars()
    }

    /**
     * When system bars are animating away, only reset the insets when the fade ends.
     */
    private fun resetInsetsWhenFadeEnds(
        view: View,
        bottom: (WindowInsetsCompat) -> Int,
    ): (WindowInsetsCompat) -> Int {
        fun WindowInsetsAnimationCompat.animatesBars() = typeMask and systemBars() != 0

        var barsAnimating = false
        var heldInsets: WindowInsetsCompat? = null
        ViewCompat.setWindowInsetsAnimationCallback(
            view,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onPrepare(animation: WindowInsetsAnimationCompat) {
                    if (animation.animatesBars()) {
                        barsAnimating = true
                    }
                }

                // required override; the per-frame animated insets are not used
                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: List<WindowInsetsAnimationCompat>,
                ): WindowInsetsCompat = insets

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    if (!animation.animatesBars()) return
                    barsAnimating = false
                    val held = heldInsets ?: return
                    heldInsets = null
                    ViewCompat.dispatchApplyWindowInsets(view, held)
                }
            },
        )
        return { insets ->
            val target = bottom(insets)
            if (barsAnimating && target < view.paddingBottom) {
                heldInsets = insets
                view.paddingBottom
            } else {
                heldInsets = null
                target
            }
        }
    }

    /**
     * Allows a user to tap the inset below 'show answer' to flip or answer a card.
     * The inset is the same color as 'show answer', so it looks to be an extension
     * of the button.
     */
    private fun extendAnswerButtonsIntoInsets(answerArea: ViewGroup) {
        val buttons =
            listOf(
                R.id.flashcard_layout_flip,
                R.id.flashcard_layout_ease1,
                R.id.flashcard_layout_ease2,
                R.id.flashcard_layout_ease3,
                R.id.flashcard_layout_ease4,
            ).map { answerArea.findViewById<View>(it) }
        answerArea.touchDelegate = AnswerBandTouchDelegate(answerArea, buttons)
    }

    /** Routes a touch below a button to the button itself. */
    private class AnswerBandTouchDelegate(
        private val answerArea: ViewGroup,
        private val buttons: List<View>,
    ) : TouchDelegate(Rect(), answerArea) {
        /** The button's delegate which took the current gesture's DOWN */
        private var active: TouchDelegate? = null

        /** The button hovered by explore by touch, via its band */
        private var hovered: ButtonBandDelegate? = null

        /** A delegate per shown button, bounded by the button and its bands as laid out now */
        private fun bandDelegates(): List<ButtonBandDelegate> =
            buttons.filter { it.isShown }.map { ButtonBandDelegate(answerArea.touchBoundsOf(it), it) }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                // bounds are read at the DOWN, so a layout pass mid-gesture cannot stale them
                active = bandDelegates().firstOrNull { it.takes(event) }
                return active != null
            }
            return active?.takes(event) ?: false
        }

        /** Handle talkback events: the area below the buttons delegates to the buttons. */
        @RequiresApi(Build.VERSION_CODES.Q)
        override fun onTouchExplorationHoverEvent(event: MotionEvent): Boolean {
            val target =
                if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) {
                    null
                } else {
                    bandDelegates().firstOrNull { it.bounds.contains(event.x.toInt(), event.y.toInt()) }
                }
            if (target?.button === hovered?.button) return target?.hovers(event, event.action) ?: false
            // the finger crossed onto, off, or between bands: switch the buttons' hover
            hovered?.hovers(event, MotionEvent.ACTION_HOVER_EXIT)
            hovered = target
            return target?.hovers(event, MotionEvent.ACTION_HOVER_ENTER) ?: false
        }

        /** The bands' regions: [View] forwards explore by touch inside them to [onTouchExplorationHoverEvent] */
        @RequiresApi(Build.VERSION_CODES.Q)
        override fun getTouchDelegateInfo(): TouchDelegateInfo {
            val bands = bandDelegates()
            // TouchDelegateInfo rejects an empty map: with no button shown there are no bands
            if (bands.isEmpty()) return super.getTouchDelegateInfo()
            return TouchDelegateInfo(bands.associate { Region(it.bounds) to it.button })
        }
    }

    /** A button's [TouchDelegate], keeping [bounds] and [button] for [AnswerBandTouchDelegate] */
    private class ButtonBandDelegate(
        val bounds: Rect,
        val button: View,
    ) : TouchDelegate(bounds, button)

    /**
     * Immersive review: fades the overlaid controls in and out with the system bars
     */
    private fun syncControlsWithSystemBars() {
        if (fullscreenMode == FullScreenMode.BUTTONS_AND_MENU) return
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root_layout)) { _, insets ->
            val visible = insets.isVisible(navigationBars())
            if (visible == immersiveBarsVisible) return@setOnApplyWindowInsetsListener insets

            immersiveBarsVisible = visible
            Timber.d("System bar visibility change. Visible: %b", visible)

            fun toggleWithAnimation(
                @IdRes id: Int,
            ) {
                val view = findViewById<View>(id)
                if (visible) showViewWithAnimation(view) else hideViewWithAnimation(view)
            }

            toggleWithAnimation(R.id.toolbar_container)
            if (fullscreenMode == FullScreenMode.FULLSCREEN_ALL_GONE) {
                toggleWithAnimation(R.id.top_bar)
                toggleWithAnimation(R.id.answer_options_layout)
            }
            insets
        }
    }

    override fun onCollectionLoaded(col: Collection) {
        super.onCollectionLoaded(col)
        if (Intent.ACTION_VIEW == intent.action) {
            Timber.d("onCreate() :: received Intent with action = %s", intent.action)
            selectDeckFromExtra()
        }
        // Load the first card and start reviewing. Uses the answer card
        // task to load a card, but since we send null
        // as the card to answer, no card will be answered.
        // AnkiDroid Rafael: lousa e modo estilete ligados por regra, em todos os baralhos;
        // os botoes so servem para desligar (e a escolha vale ate ele religar)
        prefWhiteboard = !sharedPrefs().getBoolean("rafaelLousaDesligada", false)
        if (prefWhiteboard) {
            setWhiteboardEnabledState(true)
            setWhiteboardVisibility(true)
            toggleStylus = !sharedPrefs().getBoolean("rafaelEstileteDesligado", false)
            whiteboard!!.toggleStylus = toggleStylus
        }

        val isMicToolbarEnabled = MetaDB.getMicToolbarState(this, parentDid)
        if (isMicToolbarEnabled) {
            openMicToolbar()
        }

        launchCatchingTask {
            withCol { startTimebox() }
            updateCardAndRedraw()
        }
        disableDrawerSwipeOnConflicts()

        // Set full screen/immersive mode if needed
        if (prefFullscreenReview) {
            hideSystemBars()
        }
        setRenderWorkaround(this)
    }

    fun redo() {
        launchCatchingTask { redoAndShowSnackbar(ACTION_SNACKBAR_TIME) }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        // 100ms was not enough on my device (Honor 9 Lite -  Android Pie)
        delayedHide(1000)
        if (drawerToggle.onOptionsItemSelected(item)) {
            return true
        }

        Flag.entries.find { it.id == item.itemId }?.let { flag ->
            Timber.i("Reviewer:: onOptionItemSelected Flag - ${flag.name} clicked")
            onFlag(currentCard, flag)
            return true
        }

        when (item.itemId) {
            android.R.id.home -> {
                Timber.i("Reviewer:: Home button pressed")
                closeReviewer(RESULT_OK)
            }
            R.id.action_undo -> {
                Timber.i("Reviewer:: Undo button pressed")
                if (showWhiteboard && whiteboard != null && !whiteboard!!.undoEmpty()) {
                    whiteboard!!.undo()
                } else {
                    undo()
                }
            }
            R.id.action_redo -> {
                Timber.i("Reviewer:: Redo button pressed")
                redo()
            }
            R.id.action_reset_card_progress -> {
                Timber.i("Reviewer:: Reset progress button pressed")
                showResetCardDialog()
            }
            R.id.action_mark_card -> {
                Timber.i("Reviewer:: Mark button pressed")
                onMark(currentCard)
            }
            R.id.action_replay -> {
                Timber.i("Reviewer:: Replay media button pressed (from menu)")
                playMedia(doMediaReplay = true)
            }
            R.id.action_toggle_mic_tool_bar -> {
                Timber.i("Reviewer:: Voice playback visibility set to %b", !isMicToolBarVisible)
                // Check permission to record and request if not granted
                openOrToggleMicToolbar()
            }
            R.id.action_tag -> {
                Timber.i("Reviewer:: Tag button pressed")
                showTagsDialog()
            }
            R.id.action_rafael_sync -> {
                Timber.i("Reviewer:: Sincronizar pressionado")
                rafaelSincronizarNaRevisao(manual = true)
            }
            R.id.action_rafael_toggle_answer_buttons -> {
                // AnkiDroid Rafael: alterna a barra de respostas entre cima e baixo
                val chave = getString(R.string.answer_buttons_position_preference)
                val posicoes = arrayOf("bottom", "top", "right", "left", "float_v", "float_h")
                val nomes =
                    arrayOf<CharSequence>(
                        "Embaixo",
                        "Em cima",
                        "\u00c0 direita",
                        "\u00c0 esquerda",
                        "Flutuante em p\u00e9 (arraste pela al\u00e7a; dois toques deitam)",
                        "Flutuante deitada (arraste pela al\u00e7a; dois toques p\u00f5em em p\u00e9)",
                    )
                AlertDialog
                    .Builder(this)
                    .setTitle("Bot\u00f5es de resposta")
                    .setSingleChoiceItems(nomes, posicoes.indexOf(sharedPrefs().getString(chave, "bottom"))) { dialog, qual ->
                        dialog.dismiss()
                        Timber.i("Reviewer:: barra de respostas -> %s", posicoes[qual])
                        sharedPrefs().edit().putString(chave, posicoes[qual]).apply()
                        recreate()
                    }.show()
            }
            R.id.action_rafael_anel -> rafaelAnelReconfigurar()
            R.id.action_rafael_anel_teste -> rafaelAnelAbrirTeste()
            R.id.action_rafael_tela_cheia -> rafaelAlternarTelaCheia()
            R.id.action_rafael_assunto -> rafaelAbrirAssunto()
            R.id.action_corrigir_card -> {
                Timber.i("Reviewer:: Corrigir card button pressed")
                showCorrigirCardDialog()
            }
            R.id.action_edit -> {
                Timber.i("Reviewer:: Edit note button pressed")
                editCard()
            }
            R.id.action_bury_card -> buryCard()
            R.id.action_bury_note -> buryNote()
            R.id.action_suspend_card -> suspendCard()
            R.id.action_suspend_note -> suspendNote()
            R.id.action_reschedule_card -> showDueDateDialog()
            R.id.action_reset_card_progress -> showResetCardDialog()
            R.id.action_delete -> {
                Timber.i("Reviewer:: Delete note button pressed")
                showDeleteNoteDialog()
            }
            R.id.action_toggle_auto_advance -> {
                Timber.i("Reviewer:: Toggle Auto Advance button pressed")
                toggleAutoAdvance()
            }
            R.id.action_change_whiteboard_pen_color -> {
                Timber.i("Reviewer:: Pen Color button pressed")
                changeWhiteboardPenColor()
            }
            R.id.action_save_whiteboard -> {
                Timber.i("Reviewer:: Save whiteboard button pressed")
                if (whiteboard != null) {
                    try {
                        val savedWhiteboardFileName = whiteboard!!.saveWhiteboard(TimeManager.time).path
                        showSnackbar(getString(R.string.white_board_image_saved, savedWhiteboardFileName), Snackbar.LENGTH_SHORT)
                    } catch (e: Exception) {
                        Timber.w(e)
                        showSnackbar(getString(R.string.white_board_image_save_failed, e.localizedMessage), Snackbar.LENGTH_SHORT)
                    }
                }
            }
            R.id.action_clear_whiteboard -> {
                Timber.i("Reviewer:: Clear whiteboard button pressed")
                clearWhiteboard()
            }
            R.id.action_hide_whiteboard -> { // toggle whiteboard visibility
                Timber.i("Reviewer:: Whiteboard visibility set to %b", !showWhiteboard)
                setWhiteboardVisibility(!showWhiteboard)
                refreshActionBar()
            }
            R.id.action_toggle_eraser -> { // toggle eraser mode
                // AnkiDroid Rafael: no lugar da borracha (a S Pen ja tem a dela), apaga tudo da lousa
                Timber.i("Reviewer:: Apagar tudo da lousa (botao da borracha)")
                clearWhiteboard()
            }
            R.id.action_toggle_stylus -> { // toggle stylus mode
                Timber.i("Reviewer:: Stylus set to %b", !toggleStylus)
                toggleStylus = !toggleStylus
                whiteboard!!.toggleStylus = toggleStylus
                MetaDB.storeWhiteboardStylusState(this, parentDid, toggleStylus)
                sharedPrefs().edit().putBoolean("rafaelEstileteDesligado", !toggleStylus).apply()
                refreshActionBar()
            }
            R.id.action_toggle_whiteboard -> {
                toggleWhiteboard()
            }
            R.id.action_open_deck_options -> {
                Timber.i("Reviewer:: Opening deck options")
                val i =
                    com.ichi2.anki.pages.DeckOptions
                        .getIntent(this, getColUnsafe.decks.current().id)
                deckOptionsLauncher.launch(i)
            }
            R.id.action_select_tts -> {
                Timber.i("Reviewer:: Select TTS button pressed")
                showSelectTtsDialogue()
            }
            R.id.action_add_note_reviewer -> {
                Timber.i("Reviewer:: Add note button pressed")
                addNote()
            }
            R.id.action_card_info -> {
                Timber.i("Card Viewer:: Card Info")
                openCardInfo()
            }
            R.id.action_previous_card_info -> {
                Timber.i("Card Viewer:: Previous Card Info")
                openPreviousCardInfo()
            }
            R.id.user_action_1 -> userAction(1)
            R.id.user_action_2 -> userAction(2)
            R.id.user_action_3 -> userAction(3)
            R.id.user_action_4 -> userAction(4)
            R.id.user_action_5 -> userAction(5)
            R.id.user_action_6 -> userAction(6)
            R.id.user_action_7 -> userAction(7)
            R.id.user_action_8 -> userAction(8)
            R.id.user_action_9 -> userAction(9)
            else -> {
                return super.onOptionsItemSelected(item)
            }
        }
        return true
    }

    public override fun toggleWhiteboard() {
        prefWhiteboard = !prefWhiteboard
        Timber.i("Reviewer:: Whiteboard enabled state set to %b", prefWhiteboard)
        // Even though the visibility is now stored in its own setting, we want it to be dependent
        // on the enabled status
        setWhiteboardEnabledState(prefWhiteboard)
        setWhiteboardVisibility(prefWhiteboard)
        sharedPrefs().edit().putBoolean("rafaelLousaDesligada", !prefWhiteboard).apply()
        if (prefWhiteboard) {
            // religou a lousa: volta com o modo estilete (caneta escreve, dedo rola)
            toggleStylus = !sharedPrefs().getBoolean("rafaelEstileteDesligado", false)
            whiteboard?.toggleStylus = toggleStylus
        }
        if (!prefWhiteboard) {
            colorPalette.visibility = View.GONE
        }
        refreshActionBar()
        rafaelAplicarEspacoParaEscrever()
    }

    override fun rafaelQuerEspacoParaEscrever(): Boolean = prefWhiteboard && !isDisplayingAnswer

    public override fun toggleEraser() {
        val whiteboardIsShownAndHasStrokes = showWhiteboard && whiteboard?.undoEmpty() == false
        if (whiteboardIsShownAndHasStrokes) {
            Timber.i("Reviewer:: Whiteboard eraser mode set to %b", !isEraserMode)
            isEraserMode = !isEraserMode
            whiteboard?.reviewerEraserModeIsToggledOn = isEraserMode

            refreshActionBar() // Switch the eraser item's title

            // Keep ripple effect on the eraser button after the eraser mode is activated.
            toolbar.post {
                val eraserButtonView = toolbar.findViewById<View>(R.id.action_toggle_eraser)
                eraserButtonView?.apply {
                    isPressed = isEraserMode
                    isActivated = isEraserMode
                }
            }

            if (isEraserMode) {
                startMonitoringEraserButtonRipple()
                showSnackbar(getString(R.string.white_board_eraser_enabled), 1000)
            } else {
                stopMonitoringEraserButtonRipple()
                showSnackbar(getString(R.string.white_board_eraser_disabled), 1000)
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    /**
     * The eraser button ripple should be shown while the eraser mode is activated,
     * but the ripple gets removed after some timings
     * (e.g., when the three dot menu opens,
     *        when the side drawer opens & closes,
     *        when the button is long-pressed)
     * In such timings, this function re-press the button to re-display the ripple.
     */
    private val checkEraserButtonRippleRunnable =
        object : Runnable {
            override fun run() {
                val eraserButtonView = toolbar.findViewById<View>(R.id.action_toggle_eraser)
                if (isEraserMode && eraserButtonView?.isPressed == false) {
                    Timber.d("eraser button ripple monitoring: unpressed status detected, and re-pressed")
                    eraserButtonView.isPressed = true
                    eraserButtonView.isActivated = true
                }
                handler.postDelayed(this, 100) // monitor every 100ms
            }
        }

    private fun startMonitoringEraserButtonRipple() {
        Timber.d("eraser button ripple monitoring: started")
        handler.post(checkEraserButtonRippleRunnable)
    }

    private fun stopMonitoringEraserButtonRipple() {
        Timber.d("eraser button ripple monitoring: stopped")
        handler.removeCallbacks(checkEraserButtonRippleRunnable)
    }

    public override fun clearWhiteboard() {
        if (whiteboard != null) {
            whiteboard!!.clear()
        }
    }

    public override fun changeWhiteboardPenColor() {
        if (colorPalette.isGone) {
            colorPalette.visibility = View.VISIBLE
        } else {
            colorPalette.visibility = View.GONE
        }
        updateWhiteboardEditorPosition()
    }

    override fun replayVoice() {
        if (!openMicToolbar()) {
            return
        }
        if (isAudioRecordingSaved) {
            audioRecordingController?.playPausePlayer()
        } else {
            return
        }
    }

    override fun recordVoice() {
        if (!openMicToolbar()) {
            return
        }
        audioRecordingController?.toggleToRecorder()
    }

    override fun saveRecording() {
        if (!openMicToolbar()) {
            return
        }
        if (isRecording) {
            audioRecordingController?.toggleSave()
        } else {
            return
        }
    }

    override fun updateForNewCard() {
        super.updateForNewCard()
        if (prefWhiteboard && whiteboard != null) {
            whiteboard!!.clear()
        }
        audioRecordingController?.updateUIForNewCard()
    }

    override fun unblockControls() {
        if (prefWhiteboard && whiteboard != null) {
            whiteboard!!.isEnabled = true
        }
        super.unblockControls()
    }

    override fun closeReviewer(result: Int) {
        // Stop the mic recording if still pending
        if (isRecording) audioRecordingController?.stopAndSaveRecording()

        // Remove the temporary audio file
        tempAudioPath?.let { tempAudioPathToDelete ->
            if (tempAudioPathToDelete.exists()) {
                tempAudioPathToDelete.delete()
            }
        }
        super.closeReviewer(result)
    }

    /**
     *
     * @return Whether the mic toolbar is usable
     */
    @VisibleForTesting
    fun openMicToolbar(): Boolean {
        if (micToolBarLayer.visibility != View.VISIBLE || audioRecordingController == null) {
            openOrToggleMicToolbar()
        }
        return audioRecordingController != null
    }

    private fun openOrToggleMicToolbar() {
        if (!canRecordAudio(this)) {
            Timber.i("requesting 'RECORD_AUDIO' permission")
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_AUDIO_PERMISSION,
            )
        } else {
            toggleMicToolBar()
        }
    }

    private fun toggleMicToolBar() {
        Timber.i("toggle mic toolbar")
        tempAudioPath = generateTempAudioFile(this)
        if (isMicToolBarVisible) {
            micToolBarLayer.visibility = View.GONE
        } else {
            setEditorStatus(false)
            if (!isAudioUIInitialized) {
                try {
                    audioRecordingController = AudioRecordingController(context = this)
                    audioRecordingController?.createUI(
                        this,
                        micToolBarLayer,
                        initialState = RecordingState.ImmediatePlayback.CLEARED,
                        R.layout.activity_audio_recording_reviewer,
                    )
                } catch (e: Exception) {
                    Timber.w(e, "unable to add the audio recorder to toolbar")
                    CrashReportService.sendExceptionReport(e, "Unable to create recorder tool bar")
                    showThemedToast(
                        this,
                        this.getText(R.string.multimedia_editor_audio_view_create_failed).toString(),
                        true,
                    )
                }
                isAudioUIInitialized = true
            }
            micToolBarLayer.visibility = View.VISIBLE
        }
        isMicToolBarVisible = !isMicToolBarVisible

        MetaDB.storeMicToolbarState(this, parentDid, isMicToolBarVisible)

        refreshActionBar()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO_PERMISSION &&
            permissions.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            // Get get audio record permission, so we can create the record tool bar
            toggleMicToolBar()
        }
    }

    private fun showDueDateDialog() =
        launchCatchingTask {
            Timber.i("showing due date dialog")
            SetDueDateDialog.show(this@Reviewer, listOf(currentCardId!!))
        }

    private fun showResetCardDialog() {
        Timber.i("showResetCardDialog() Reset progress button pressed")
        showDialogFragment(ForgetCardsDialog())
    }

    fun addNote(fromGesture: Gesture? = null) {
        val inverseAnimation = getAnimationTransitionFromGesture(fromGesture).invert()
        Timber.i("launching 'add note'")
        addNoteLauncher.navigate(NoteEditorDestination.AddNoteFromReviewer(inverseAnimation))
    }

    @NeedsTest("Starting animation from swipe is inverse to the finishing one")
    protected fun openCardInfo(fromGesture: Gesture? = null) {
        if (currentCard == null) {
            showSnackbar(getString(R.string.multimedia_editor_something_wrong), Snackbar.LENGTH_SHORT)
            return
        }
        Timber.i("opening card info")
        val intent = CardInfoDestination(currentCard!!.id, EntryPoint.CURRENT_CARD_STUDY).toIntent(this)
        val animation = getAnimationTransitionFromGesture(fromGesture)
        intent.putExtra(EXTRA_FINISH_ANIMATION, animation.invert() as Parcelable)
        startActivityWithAnimation(intent, animation)
    }

    @NeedsTest("Starting animation from swipe is inverse to the finishing one")
    protected fun openPreviousCardInfo(fromGesture: Gesture? = null) {
        if (previousCardId == null) {
            showSnackbar(TR.cardStatsNoCardClean(), Snackbar.LENGTH_SHORT)
            return
        }
        Timber.i("opening previous card info")
        val intent = CardInfoDestination(previousCardId!!, EntryPoint.PREVIOUS_CARD_STUDY).toIntent(this)
        val animation = getAnimationTransitionFromGesture(fromGesture)
        intent.putExtra(EXTRA_FINISH_ANIMATION, animation.invert() as Parcelable)
        startActivityWithAnimation(intent, animation)
    }

    // Related to https://github.com/ankidroid/Anki-Android/pull/11061#issuecomment-1107868455
    @NeedsTest("Order of operations needs Testing around Menu (Overflow) Icons and their colors.")
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        Timber.d("onCreateOptionsMenu()")
        // NOTE: This is called every time a new question is shown via invalidate options menu
        menuInflater.inflate(R.menu.reviewer, menu)
        menu.findItem(R.id.action_flag).subMenu?.let { subMenu -> setupFlags(subMenu) }
        displayIcons(menu)
        actionButtons.setCustomButtonsStatus(menu)
        if (rafaelSyncPendente) {
            menu.findItem(R.id.action_rafael_sync)?.icon = rafaelIconeSync(pendente = true)
        }
        val alpha = Themes.ALPHA_ICON_ENABLED_LIGHT
        val markCardIcon = menu.findItem(R.id.action_mark_card)
        if (currentCard != null && isMarked(getColUnsafe, currentCard!!.note(getColUnsafe))) {
            markCardIcon.setTitle(R.string.menu_unmark_note).setIcon(R.drawable.ic_star_white)
        } else {
            markCardIcon.setTitle(TR.sentenceCase.markNote).setIcon(R.drawable.ic_star_border_white)
        }
        markCardIcon.iconAlpha = alpha

        val flagIcon = menu.findItem(R.id.action_flag)
        if (flagIcon != null) {
            if (currentCard != null) {
                val flag = currentCard!!.flag
                flagIcon.setIcon(flag.drawableRes)
                if (flag == Flag.NONE && actionButtons.status.flagsIsOverflown()) {
                    val flagColor = ThemeUtils.getThemeAttrColor(this, android.R.attr.colorControlNormal)
                    flagIcon.icon?.mutate()?.setTint(flagColor)
                }
            }
        }

        // Anki Desktop Translations
        menu.findItem(R.id.action_flag)?.title = TR.sentenceCase.flagCard
        menu.findItem(R.id.action_open_deck_options)?.title = TR.sentenceCase.deckOptions
        menu.findItem(R.id.action_reschedule_card).title = TR.sentenceCase.setDueDate
        menu.findItem(R.id.action_card_info)?.title = TR.sentenceCase.cardInfo
        menu.findItem(R.id.action_previous_card_info)?.title = TR.sentenceCase.previousCardInfo
        menu.findItem(R.id.action_delete)?.title = TR.sentenceCase.deleteNote
        // top-level (visible=false in XML) items, shown when only the card-level action is available
        menu.findItem(R.id.action_bury_card)?.title = TR.sentenceCase.buryCard
        menu.findItem(R.id.action_suspend_card)?.title = TR.sentenceCase.suspendCard
        menu.findItem(R.id.action_bury)?.let { buryItem ->
            buryItem.title = TR.studyingBury()
            buryItem.subMenu?.findItem(R.id.action_bury_card)?.title = TR.sentenceCase.buryCard
            buryItem.subMenu?.findItem(R.id.action_bury_note)?.title = TR.sentenceCase.buryNote
        }
        menu.findItem(R.id.action_suspend)?.let { suspendItem ->
            suspendItem.title = TR.studyingSuspend()
            suspendItem.subMenu?.findItem(R.id.action_suspend_card)?.title = TR.sentenceCase.suspendCard
            suspendItem.subMenu?.findItem(R.id.action_suspend_note)?.title = TR.sentenceCase.suspendNote
        }

        // Undo button
        @DrawableRes val undoIconId: Int
        val undoEnabled: Boolean
        val whiteboardIsShownAndHasStrokes = showWhiteboard && whiteboard?.undoEmpty() == false
        if (whiteboardIsShownAndHasStrokes) {
            undoIconId = R.drawable.ic_arrow_u_left_top
            undoEnabled = true
        } else {
            undoIconId = R.drawable.ic_undo_white
            undoEnabled = colIsOpenUnsafe() && (getColUnsafe.undoAvailable() || rafaelHistorico().isNotEmpty())
            this.isEraserMode = false
        }
        val alphaUndo = Themes.ALPHA_ICON_ENABLED_LIGHT
        val undoIcon = menu.findItem(R.id.action_undo)
        undoIcon.setIcon(undoIconId)
        undoIcon.setEnabled(undoEnabled).iconAlpha = alphaUndo
        undoIcon.actionView!!.isEnabled = undoEnabled
        val toggleEraserIcon = menu.findItem((R.id.action_toggle_eraser))
        if (colIsOpenUnsafe()) { // Required mostly because there are tests where `col` is null
            if (whiteboardIsShownAndHasStrokes) {
                // Make Undo action title to whiteboard Undo specific one
                undoIcon.title = resources.getString(R.string.undo_action_whiteboard_last_stroke)

                // Show whiteboard Eraser action button
                if (!actionButtons.status.toggleEraserIsDisabled()) {
                    toggleEraserIcon.isVisible = true
                }
            } else {
                // Disable whiteboard eraser action button
                isEraserMode = false
                whiteboard?.reviewerEraserModeIsToggledOn = isEraserMode

                if (getColUnsafe.undoAvailable()) {
                    // set the undo title to a named action ('Undo Answer Card' etc...)
                    undoIcon.title = getColUnsafe.undoLabel()
                } else {
                    // In this case, there is no object word for the verb, "Undo",
                    // so in some languages such as Japanese, which have pre/post-positional particle with the object,
                    // we need to use the string for just "Undo" instead of the string for "Undo %s".
                    undoIcon.title = resources.getString(R.string.undo)
                    undoIcon.iconAlpha = Themes.ALPHA_ICON_DISABLED_LIGHT
                }
            }

            // Set the undo tooltip, only if the icon is shown in the action bar
            undoIcon.actionView?.let { undoView ->
                TooltipCompat.setTooltipText(undoView, undoIcon.title)
            }

            menu.findItem(R.id.action_redo)?.apply {
                if (getColUnsafe.redoAvailable()) {
                    title = getColUnsafe.redoLabel()
                    iconAlpha = Themes.ALPHA_ICON_ENABLED_LIGHT
                    isEnabled = true
                } else {
                    setTitle(R.string.redo)
                    iconAlpha = Themes.ALPHA_ICON_DISABLED_LIGHT
                    isEnabled = false
                }
            }
        }
        menu.findItem(R.id.action_toggle_auto_advance).apply {
            if (actionButtons.status.autoAdvanceMenuIsNeverShown()) return@apply
            // always show if enabled (to allow disabling)
            // otherwise show if it will have an effect
            isVisible = automaticAnswer.isEnabled() || automaticAnswer.isUsable()
        }

        val toggleWhiteboardIcon = menu.findItem(R.id.action_toggle_whiteboard)
        val toggleStylusIcon = menu.findItem(R.id.action_toggle_stylus)
        val hideWhiteboardIcon = menu.findItem(R.id.action_hide_whiteboard)
        val changePenColorIcon = menu.findItem(R.id.action_change_whiteboard_pen_color)
        // White board button
        if (prefWhiteboard) {
            // Configure the whiteboard related items in the action bar
            toggleWhiteboardIcon.setTitle(R.string.disable_whiteboard)
            // Always allow "Disable Whiteboard", even if "Enable Whiteboard" is disabled
            toggleWhiteboardIcon.isVisible = true
            if (!actionButtons.status.toggleStylusIsDisabled()) {
                toggleStylusIcon.isVisible = true
            }
            if (!actionButtons.status.hideWhiteboardIsDisabled()) {
                hideWhiteboardIcon.isVisible = true
            }
            if (!actionButtons.status.clearWhiteboardIsDisabled()) {
                menu.findItem(R.id.action_clear_whiteboard).isVisible = true
            }
            if (!actionButtons.status.saveWhiteboardIsDisabled()) {
                menu.findItem(R.id.action_save_whiteboard).isVisible = true
            }
            if (!actionButtons.status.whiteboardPenColorIsDisabled()) {
                changePenColorIcon.isVisible = true
            }
            val whiteboardIcon = ContextCompat.getDrawable(applicationContext, R.drawable.ic_gesture_white)!!.mutate()
            val stylusIcon = ContextCompat.getDrawable(this, R.drawable.ic_gesture_stylus)!!.mutate()
            val whiteboardColorPaletteIcon = ContextCompat.getDrawable(applicationContext, R.drawable.ic_color_lens_white_24dp)!!.mutate()
            val eraserIcon = ContextCompat.getDrawable(applicationContext, R.drawable.ic_clear_white)!!.mutate()
            if (showWhiteboard) {
                // "hide whiteboard" icon
                whiteboardIcon.alpha = Themes.ALPHA_ICON_ENABLED_LIGHT
                hideWhiteboardIcon.icon = whiteboardIcon
                hideWhiteboardIcon.setTitle(R.string.hide_whiteboard)
                whiteboardColorPaletteIcon.alpha = Themes.ALPHA_ICON_ENABLED_LIGHT
                // eraser icon
                toggleEraserIcon.icon = eraserIcon
                toggleEraserIcon.setTitle(R.string.clear_whiteboard)
                // whiteboard editor icon
                changePenColorIcon.icon = whiteboardColorPaletteIcon
                if (toggleStylus) {
                    toggleStylusIcon.setTitle(R.string.disable_stylus)
                    stylusIcon.alpha = Themes.ALPHA_ICON_ENABLED_LIGHT
                } else {
                    toggleStylusIcon.setTitle(R.string.enable_stylus)
                    stylusIcon.alpha = Themes.ALPHA_ICON_DISABLED_LIGHT
                }
                toggleStylusIcon.icon = stylusIcon
            } else {
                whiteboardIcon.alpha = Themes.ALPHA_ICON_DISABLED_LIGHT
                hideWhiteboardIcon.icon = whiteboardIcon
                hideWhiteboardIcon.setTitle(R.string.show_whiteboard)
                whiteboardColorPaletteIcon.alpha = Themes.ALPHA_ICON_DISABLED_LIGHT
                stylusIcon.alpha = Themes.ALPHA_ICON_DISABLED_LIGHT
                toggleStylusIcon.isEnabled = false
                toggleStylusIcon.icon = stylusIcon
                changePenColorIcon.isEnabled = false
                changePenColorIcon.icon = whiteboardColorPaletteIcon
                colorPalette.visibility = View.GONE
            }
        } else {
            toggleWhiteboardIcon.setTitle(R.string.enable_whiteboard)
        }
        if (colIsOpenUnsafe() && getColUnsafe.decks.isFiltered(parentDid)) {
            menu.findItem(R.id.action_open_deck_options).isVisible = false
        }
        if (tts.enabled && !actionButtons.status.selectTtsIsDisabled()) {
            menu.findItem(R.id.action_select_tts).isVisible = true
        }
        if (!suspendNoteAvailable() && !actionButtons.status.suspendIsDisabled()) {
            menu.findItem(R.id.action_suspend).isVisible = false
            menu.findItem(R.id.action_suspend_card).isVisible = true
        }
        if (!buryNoteAvailable() && !actionButtons.status.buryIsDisabled()) {
            menu.findItem(R.id.action_bury).isVisible = false
            menu.findItem(R.id.action_bury_card).isVisible = true
        }

        val voicePlaybackIcon = menu.findItem(R.id.action_toggle_mic_tool_bar)
        if (isMicToolBarVisible) {
            voicePlaybackIcon.setTitle(R.string.menu_disable_voice_playback)
            // #18477: always show 'disable', even if 'enable' was invisible
            voicePlaybackIcon.isVisible = true
        } else {
            voicePlaybackIcon.setTitle(R.string.menu_enable_voice_playback)
        }

        increaseHorizontalPaddingOfOverflowMenuIcons(menu)
        tintOverflowMenuIcons(menu, skipIf = { isFlagItem(it) })

        return super.onCreateOptionsMenu(menu)
    }

    private fun setupFlags(subMenu: SubMenu) {
        lifecycleScope.launch {
            for ((flag, displayName) in Flag.queryDisplayNames(this@Reviewer)) {
                subMenu.findItem(flag.id).title = displayName
            }
        }
    }

    @SuppressLint("RestrictedApi")
    private fun displayIcons(menu: Menu) {
        try {
            if (menu is MenuBuilder) {
                menu.setOptionalIconsVisible(true)
            }
        } catch (e: Exception) {
            Timber.w(e, "Failed to display icons in Over flow menu")
        } catch (e: Error) {
            Timber.w(e, "Failed to display icons in Over flow menu")
        }
    }

    private fun isFlagItem(menuItem: MenuItem): Boolean = flagItemIds.contains(menuItem.itemId)

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (answerFieldIsFocused()) {
            return super.onKeyDown(keyCode, event)
        }
        if (processor.onKeyDown(event) || super.onKeyDown(keyCode, event)) {
            return true
        }
        return false
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (processor.onGenericMotionEvent(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun canAccessScheduler(): Boolean = true

    override fun performReload() {
        launchCatchingTask { updateCardAndRedraw() }
    }

    override fun displayAnswerBottomBar() {
        super.displayAnswerBottomBar()
        // Set correct label and background resource for each button
        // Note that it's necessary to set the resource dynamically as the ease2 / ease3 buttons
        // (which libanki expects ease to be 2 and 3) can either be hard, good, or easy - depending on num buttons shown
        val background = getBackgroundColors(this)
        val textColor = getTextColors(this)
        easeButton1!!.setVisibility(View.VISIBLE)
        easeButton1!!.setColor(background[0])
        easeButton4!!.setColor(background[3])
        // Ease 2 is "hard"
        easeButton2!!.setup(background[1], textColor[1], R.string.ease_button_hard)
        easeButton2!!.requestFocus()
        // Ease 3 is good
        easeButton3!!.setup(background[2], textColor[2], R.string.ease_button_good)
        easeButton4!!.setVisibility(View.VISIBLE)
        easeButton3!!.requestFocus()
        if (rafaelBarraVertical) aplicarNumerosNaBarraDireita()
        rafaelSoDoisBotoesNoCertoErrado()

        // Show next review time
        if (shouldShowNextReviewTime()) {
            val state = queueState!!
            launchCatchingTask {
                val labels =
                    withCol { sched.describeNextStates(state.states) }
                        .let { l -> if (rafaelBarraVertical) l.map { tempoCompacto(it) } else l }
                easeButton1!!.nextTime = labels[0]
                easeButton2!!.nextTime = labels[1]
                easeButton3!!.nextTime = labels[2]
                easeButton4!!.nextTime = labels[3]
                if (rafaelBarraVertical) aplicarNumerosNaBarraDireita(labels)
                rafaelSoDoisBotoesNoCertoErrado()
            }
        }
    }

    /**
     * AnkiDroid Rafael (v80): nos cards de certo/errado do site (tipo de nota "Certo/Errado (Concurso)")
     * ficam so 2 botoes de resposta: Errei (1) e Facil (4). Nos outros cards, os 4 de sempre.
     */
    private fun rafaelSoDoisBotoesNoCertoErrado() {
        val certoErrado =
            try {
                currentCard
                    ?.note(getColUnsafe)
                    ?.notetype
                    ?.name
                    ?.startsWith(RafaelCeActivity.TIPO) == true
            } catch (e: Exception) {
                false
            }
        if (certoErrado) {
            easeButton2?.hide()
            easeButton3?.hide()
        }
    }

    /** AnkiDroid Rafael: com a barra na direita, os botoes mostram so os numeros 1 a 4 */
    private fun aplicarNumerosNaBarraDireita(tempos: List<String>? = null) {
        val eases = intArrayOf(R.id.ease1, R.id.ease2, R.id.ease3, R.id.ease4)
        val temposViews = intArrayOf(R.id.nextTime1, R.id.nextTime2, R.id.nextTime3, R.id.nextTime4)
        val largura = (72 * resources.displayMetrics.density).toInt()
        for (i in eases.indices) {
            // o tempo vai na mesma linha do numero; a linha propria do tempo fica escondida
            findViewById<View>(temposViews[i]).visibility = View.GONE
            findViewById<TextView>(eases[i]).apply {
                val tempo = tempos?.getOrNull(i)?.takeIf { it.isNotBlank() }
                text = if (tempo != null) "${i + 1} \u00b7 $tempo" else (i + 1).toString()
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
                setSingleLine(true)
                gravity = android.view.Gravity.CENTER
                // texto deitado (girado 90 graus): a largura fixa vira a altura ocupada no botao
                layoutParams = LinearLayout.LayoutParams(largura, ViewGroup.LayoutParams.WRAP_CONTENT)
                rotation = 90f
            }
        }
    }

    /** AnkiDroid Rafael: "<10min(s)" -> "<10 min", "8dia(s)" -> "8 d", "2mes(es)" -> "2 m", "1ano(s)" -> "1 a" */
    private fun tempoCompacto(rotulo: String): String {
        val m = Regex("""^\s*([<>]?)\s*([\d.,]+)\s*(\p{L}+)""").find(rotulo) ?: return rotulo
        val (sinal, numero, unidade) = m.destructured
        val u = unidade.lowercase()
        val curta =
            when {
                u.startsWith("s") -> "s"
                u.startsWith("min") -> "min"
                u.startsWith("h") -> "h"
                u.startsWith("d") -> "d"
                u.startsWith("m") -> "m"
                u.startsWith("a") || u.startsWith("y") -> "a"
                else -> return rotulo
            }
        return "$sinal$numero $curta"
    }

    override fun automaticShowQuestion(action: AutomaticAnswerAction) {
        // explicitly do not call super
        if (easeButton1!!.canPerformClick) {
            action.execute(this)
        }
    }

    override fun restorePreferences(): SharedPreferences {
        val preferences = super.restorePreferences()
        prefHideDueCount = preferences.getBoolean("hideDueCount", false)
        prefShowETA = preferences.getBoolean("showETA", false)
        prefFullscreenReview = isFullScreenReview(preferences)
        actionButtons.setup(preferences)
        return preferences
    }

    override fun updateActionBar() {
        super.updateActionBar()
        updateScreenCounts()
    }

    private fun updateWhiteboardEditorPosition() {
        answerButtonsPosition =
            this
                .sharedPrefs()
                .getString("answerButtonPosition", "bottom")
        val layoutParams: RelativeLayout.LayoutParams
        when (answerButtonsPosition) {
            "none", "top", "right", "left", "float_v", "float_h" -> {
                layoutParams = colorPalette.layoutParams as RelativeLayout.LayoutParams
                layoutParams.removeRule(RelativeLayout.ABOVE)
                layoutParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                colorPalette.layoutParams = layoutParams
            }

            "bottom" -> {
                layoutParams = colorPalette.layoutParams as RelativeLayout.LayoutParams
                layoutParams.removeRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                layoutParams.addRule(RelativeLayout.ABOVE, R.id.bottom_area_layout)
                colorPalette.layoutParams = layoutParams
            }
        }
    }

    private fun updateScreenCounts() {
        val queue = queueState ?: return
        super.updateActionBar()
        val actionBar = supportActionBar
        val counts = queue.counts
        if (actionBar != null) {
            if (prefShowETA) {
                launchCatchingTask {
                    eta = withCol { sched.eta(counts, false) }
                    actionBar.subtitle = remainingTime(this@Reviewer, (eta * 60).toLong())
                }
            }
        }
        newCount = SpannableString(counts.new.toString())
        lrnCount = SpannableString(counts.lrn.toString())
        revCount = SpannableString(counts.rev.toString())
        if (prefHideDueCount) {
            revCount = SpannableString("???")
        }
        // if this code is run as a card is being answered, currentCard may be non-null but
        // the queues may be empty - we can't call countIdx() in such a case
        if (counts.count() != 0) {
            when (queue.countsIndex) {
                Counts.Queue.NEW -> newCount!!.setSpan(UnderlineSpan(), 0, newCount!!.length, 0)
                Counts.Queue.LRN -> lrnCount!!.setSpan(UnderlineSpan(), 0, lrnCount!!.length, 0)
                Counts.Queue.REV -> revCount!!.setSpan(UnderlineSpan(), 0, revCount!!.length, 0)
            }
        }
        textBarNew.text = newCount
        textBarLearn.text = lrnCount
        textBarReview.text = revCount
    }

    override fun fillFlashcard() {
        super.fillFlashcard()
        if (!isDisplayingAnswer && showWhiteboard && whiteboard != null) {
            whiteboard!!.clear()
        }
    }

    override fun onPageFinished(view: WebView) {
        super.onPageFinished(view)
        onFlagChanged()
        onMarkChanged()
        if (!displayAnswer) {
            runStateMutationHook()
        }
    }

    override suspend fun updateCurrentCard() {
        val state =
            withCol {
                sched.currentQueueState()?.apply {
                    topCard.renderOutput(this@withCol, reload = true)
                }
            }

        currentCard = state?.topCard
        queueState = state
    }

    /**
     * Answer the current card, update the scheduler and checks if the timebox limit has been reached
     * and, if so, displays a dialog to the user
     * @param rating The user's rating for the card
     */
    override suspend fun answerCardInner(rating: Rating) {
        rafaelDefinirSyncPendente(true) // toda resposta e uma mudanca ainda nao sincronizada
        val state = queueState!!
        val cardId = currentCard!!.id
        Timber.d("answerCardInner: $cardId $rating")
        var wasLeech = false
        undoableOp(this) {
            sched.answerCard(state, rating).also {
                wasLeech = sched.stateIsLeech(state.states.again)
            }
        }.also {
            previousCardId = cardId
            rafaelGuardarNoHistorico(cardId)
            if (rating == Rating.AGAIN && wasLeech) {
                state.topCard.load(getColUnsafe)
                val leechMessage: String =
                    if (state.topCard.queue.buriedOrSuspended()) {
                        resources.getString(R.string.leech_suspend_notification)
                    } else {
                        resources.getString(R.string.leech_notification)
                    }
                showSnackbar(leechMessage, Snackbar.LENGTH_SHORT)
            }
        }

        // showing the timebox reached dialog if the timebox is reached
        val timebox = withCol { timeboxReached() }
        if (timebox != null) {
            dealWithTimeBox(timebox)
        }
    }

    private suspend fun dealWithTimeBox(timebox: Collection.TimeboxReached) {
        val nCards = timebox.reps
        val nMins = timebox.secs / 60
        val mins = resources.getQuantityString(R.plurals.in_minutes, nMins, nMins)
        val timeboxMessage = resources.getQuantityString(R.plurals.timebox_reached, nCards, nCards, mins)
        suspendCancellableCoroutine { coroutines ->
            Timber.i("Showing timebox reached dialog")
            AlertDialog.Builder(this).show {
                title(R.string.timebox_reached_title)
                message(text = timeboxMessage)
                positiveButton(R.string.dialog_continue) {
                    coroutines.resume(Unit)
                }
                negativeButton(text = CollectionManager.TR.studyingFinish()) {
                    coroutines.resume(Unit)
                    finish()
                }
                cancelable(true)
                setOnCancelListener {
                    coroutines.resume(Unit)
                }
            }
        }
    }

    override fun displayCardQuestion() {
        statesMutated = false
        // show timer, if activated in the deck's preferences
        answerTimer.setupForCard(getColUnsafe, currentCard!!)
        delayedHide(100)
        super.displayCardQuestion()
    }

    @VisibleForTesting
    override fun displayCardAnswer() {
        if (queueState?.customSchedulingJs?.isEmpty() == true) {
            statesMutated = true
        }
        if (!statesMutated) {
            executeFunctionWithDelay(50) { displayCardAnswer() }
            return
        }

        delayedHide(100)
        if (stopTimerOnAnswer) {
            answerTimer.pause()
        }
        super.displayCardAnswer()
    }

    private fun runStateMutationHook() {
        val state = queueState ?: return
        if (state.customSchedulingJs.isEmpty()) {
            statesMutated = true
            return
        }
        val key = customSchedulingKey
        val js = state.customSchedulingJs
        webView?.evaluateJavascript(
            """
        anki.mutateNextCardStates('$key', async (states, customData, ctx) => { $js })
            .catch(err => { console.log(err); window.location.href = "state-mutation-error:"; });
""",
        ) { result ->
            if ("null" == result) {
                // eval failed, usually a syntax error
                // Note, we get "null" (string) and not null
                statesMutated = true
            }
        }
    }

    override fun onStateMutationError() {
        super.onStateMutationError()
        statesMutated = true
    }

    override fun initLayout() {
        super.initLayout()
        if (!showRemainingCardCount) {
            textBarNew.visibility = View.GONE
            textBarLearn.visibility = View.GONE
            textBarReview.visibility = View.GONE
        }

        // can't move this into onCreate due to mTopBarLayout
        val mark = topBarLayout!!.findViewById<ImageView>(R.id.mark_icon)
        val flag = topBarLayout!!.findViewById<ImageView>(R.id.flag_icon)
        cardMarker = CardMarker(mark, flag)
    }

    override fun switchTopBarVisibility(visible: Int) {
        super.switchTopBarVisibility(visible)
        answerTimer.setVisibility(visible)
        if (showRemainingCardCount) {
            textBarNew.visibility = visible
            textBarLearn.visibility = visible
            textBarReview.visibility = visible
        }
    }

    override fun initControls() {
        super.initControls()
        if (prefWhiteboard) {
            setWhiteboardVisibility(showWhiteboard)
        }
        if (showRemainingCardCount) {
            textBarNew.visibility = View.VISIBLE
            textBarLearn.visibility = View.VISIBLE
            textBarReview.visibility = View.VISIBLE
        }
    }

    override fun executeCommand(
        which: ViewerCommand,
        fromGesture: Gesture?,
    ): Boolean {
        when (which) {
            ViewerCommand.TOGGLE_FLAG_RED -> {
                toggleFlag(Flag.RED)
                return true
            }
            ViewerCommand.TOGGLE_FLAG_ORANGE -> {
                toggleFlag(Flag.ORANGE)
                return true
            }
            ViewerCommand.TOGGLE_FLAG_GREEN -> {
                toggleFlag(Flag.GREEN)
                return true
            }
            ViewerCommand.TOGGLE_FLAG_BLUE -> {
                toggleFlag(Flag.BLUE)
                return true
            }
            ViewerCommand.TOGGLE_FLAG_PINK -> {
                toggleFlag(Flag.PINK)
                return true
            }
            ViewerCommand.TOGGLE_FLAG_TURQUOISE -> {
                toggleFlag(Flag.TURQUOISE)
                return true
            }
            ViewerCommand.TOGGLE_FLAG_PURPLE -> {
                toggleFlag(Flag.PURPLE)
                return true
            }
            ViewerCommand.UNSET_FLAG -> {
                onFlag(currentCard, Flag.NONE)
                return true
            }
            ViewerCommand.MARK -> {
                onMark(currentCard)
                return true
            }
            ViewerCommand.REDO -> {
                redo()
                return true
            }
            ViewerCommand.ADD_NOTE -> {
                addNote(fromGesture)
                return true
            }
            ViewerCommand.CARD_INFO -> {
                openCardInfo(fromGesture)
                return true
            }
            ViewerCommand.PREVIOUS_CARD_INFO -> {
                openPreviousCardInfo(fromGesture)
                return true
            }
            ViewerCommand.RESCHEDULE_NOTE -> {
                showDueDateDialog()
                return true
            }
            ViewerCommand.TOGGLE_AUTO_ADVANCE -> {
                toggleAutoAdvance()
                return true
            }
            ViewerCommand.USER_ACTION_1 -> {
                userAction(1)
                return true
            }
            ViewerCommand.USER_ACTION_2 -> {
                userAction(2)
                return true
            }
            ViewerCommand.USER_ACTION_3 -> {
                userAction(3)
                return true
            }
            ViewerCommand.USER_ACTION_4 -> {
                userAction(4)
                return true
            }
            ViewerCommand.USER_ACTION_5 -> {
                userAction(5)
                return true
            }
            ViewerCommand.USER_ACTION_6 -> {
                userAction(6)
                return true
            }
            ViewerCommand.USER_ACTION_7 -> {
                userAction(7)
                return true
            }
            ViewerCommand.USER_ACTION_8 -> {
                userAction(8)
                return true
            }
            ViewerCommand.USER_ACTION_9 -> {
                userAction(9)
                return true
            }
            else -> return super.executeCommand(which, fromGesture)
        }
    }

    @Retention(AnnotationRetention.SOURCE)
    @IntDef(1, 2, 3, 4, 5, 6, 7, 8, 9)
    annotation class UserAction

    private fun userAction(
        @UserAction number: Int,
    ) {
        Timber.v("userAction%d", number)
        loadUrlInViewer("javascript: userAction($number);")
    }

    // region AnkiDroid Rafael: "Corrigir este card" (bandeira 7 + campo Correcao)

    private fun showCorrigirCardDialog() {
        val card = currentCard ?: return
        launchCatchingTask {
            val note = withCol { getNote(card.nid) }
            if (CAMPO_CORRECAO in note) {
                showCorrigirInputDialog(card, note.getItem(CAMPO_CORRECAO))
                return@launchCatchingTask
            }
            val nomeTipo = withCol { notetypes.get(note.noteTypeId)?.name } ?: ""
            AlertDialog.Builder(this@Reviewer).show {
                title(text = "Corrigir este card")
                message(
                    text =
                        "O tipo de nota \"$nomeTipo\" ainda n\u00e3o tem o campo \"$CAMPO_CORRECAO\". Criar agora?\n\n" +
                            "A pr\u00f3xima sincroniza\u00e7\u00e3o ser\u00e1 completa (envio da cole\u00e7\u00e3o inteira): " +
                            "sincronize o PC e este app antes de criar.",
                )
                positiveButton(text = "Criar campo") { criarCampoCorrecao(card) }
                neutralButton(text = "S\u00f3 a bandeira") { marcarBandeiraCorrecao(card, Flag.PURPLE) }
                negativeButton(R.string.dialog_cancel)
            }
        }
    }

    private fun criarCampoCorrecao(card: Card) {
        launchCatchingTask {
            withProgress {
                withCol {
                    val notetype = notetypes.get(getNote(card.nid).noteTypeId)!!
                    modSchema(check = false)
                    notetypes.addFieldModChanged(notetype, notetypes.newField(CAMPO_CORRECAO))
                }
            }
            showCorrigirInputDialog(card, "")
        }
    }

    private fun showCorrigirInputDialog(
        card: Card,
        htmlAtual: String,
    ) {
        val textoAtual =
            androidx.core.text.HtmlCompat
                .fromHtml(htmlAtual, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY)
                .toString()
                .trim()
        AlertDialog
            .Builder(this)
            .show {
                title(text = "Corrigir este card")
                positiveButton(text = "Salvar")
                negativeButton(R.string.dialog_cancel)
                if (textoAtual.isNotEmpty() || card.flag == Flag.PURPLE) {
                    neutralButton(text = "Desmarcar") { salvarCorrecao(card, "", Flag.NONE) }
                }
                setView(R.layout.dialog_generic_text_input)
            }.input(
                hint = "O que est\u00e1 errado?",
                inputType =
                    android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                prefill = textoAtual,
                allowEmpty = true,
                displayKeyboard = true,
            ) { dialog, text ->
                dialog.dismiss()
                salvarCorrecao(card, text.toString().trim(), Flag.PURPLE)
            }
    }

    private fun salvarCorrecao(
        card: Card,
        texto: String,
        flag: Flag,
    ) {
        launchCatchingTask {
            val html =
                android.text.TextUtils
                    .htmlEncode(texto)
                    .replace("\n", "<br>")
            undoableOp(this@Reviewer) {
                val note = getNote(card.nid)
                note.setItem(CAMPO_CORRECAO, html)
                updateNote(note)
            }
            marcarBandeiraCorrecao(card, flag)
            showSnackbar(
                if (flag == Flag.PURPLE) "Card marcado para corre\u00e7\u00e3o" else "Marca\u00e7\u00e3o de corre\u00e7\u00e3o removida",
                Snackbar.LENGTH_SHORT,
            )
        }
    }

    private fun marcarBandeiraCorrecao(
        card: Card,
        flag: Flag,
    ) {
        val atual = currentCard
        if (atual != null && atual.id == card.id) {
            onFlag(atual, flag)
        } else {
            launchCatchingTask { undoableOp(this@Reviewer) { setUserFlagForCards(listOf(card.id), flag) } }
        }
    }

    // endregion

    private fun toggleFlag(flag: Flag) {
        if (currentCard!!.flag == flag) {
            Timber.i("Toggle flag: unsetting flag")
            onFlag(currentCard, Flag.NONE)
        } else {
            Timber.i("Toggle flag: Setting flag to %d", flag.code)
            onFlag(currentCard, flag)
        }
    }

    override fun restoreCollectionPreferences(col: Collection) {
        super.restoreCollectionPreferences(col)
        showRemainingCardCount = col.config.get("dueCounts") ?: true
        stopTimerOnAnswer = col.decks.configDictForDeckId(col.decks.current().id).stopTimerOnAnswer
    }

    override fun onSingleTap(): Boolean {
        if (prefFullscreenReview && immersiveBarsVisible) {
            delayedHide(INITIAL_HIDE_DELAY)
            return true
        }
        return false
    }

    override fun onFling() {
        if (prefFullscreenReview && immersiveBarsVisible) {
            delayedHide(INITIAL_HIDE_DELAY)
        }
    }

    override fun onCardEdited(card: Card) {
        super.onCardEdited(card)
        if (prefWhiteboard && whiteboard != null) {
            whiteboard!!.clear()
        }
        if (!isDisplayingAnswer) {
            // Editing the card may reuse mCurrentCard. If so, the scheduler won't call startTimer() to reset the timer
            // QUESTIONABLE(legacy code): Only perform this if editing the question
            card.startTimer()
        }
    }

    private val fullScreenHandler: Handler =
        object : Handler(getDefaultLooper()) {
            override fun handleMessage(msg: Message) {
                if (prefFullscreenReview) {
                    hideSystemBars()
                }
            }
        }

    /** Hide the navigation if in full-screen mode after a given period of time  */
    protected open fun delayedHide(delayMillis: Int) {
        Timber.d("Fullscreen delayed hide in %dms", delayMillis)
        fullScreenHandler.removeMessages(0)
        fullScreenHandler.sendEmptyMessageDelayed(0, delayMillis.toLong())
    }

    private fun setWhiteboardEnabledState(state: Boolean) {
        prefWhiteboard = state
        MetaDB.storeWhiteboardState(this, parentDid, state)
        if (state && whiteboard == null) {
            createWhiteboard()
        }
    }

    /** Hides the system bars for immersive review; see [syncControlsWithSystemBars] */
    private fun hideSystemBars() {
        Timber.d("hideSystemBars")
        with(WindowInsetsControllerCompat(window, window.decorView)) {
            // the bars return on swipe and stay until the next delayedHide, rather than
            // showing transiently (BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE)
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            hide(systemBars())
        }
    }

    private fun showViewWithAnimation(view: View) {
        view.alpha = 0.0f
        view.visibility = View.VISIBLE
        view
            .animate()
            .alpha(1f)
            .setDuration(ANIMATION_DURATION.toLong())
            .setListener(null)
    }

    private fun hideViewWithAnimation(view: View) {
        view
            .animate()
            .alpha(0f)
            .setDuration(ANIMATION_DURATION.toLong())
            .setListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        view.visibility = View.GONE
                    }
                },
            )
    }

    override suspend fun handlePostRequest(
        uri: PostRequestUri,
        bytes: ByteArray,
    ): ByteArray {
        uri.backendMethodName?.let { methodName ->
            return when (methodName) {
                "getSchedulingStatesWithContext" -> getSchedulingStatesWithContext()
                "setSchedulingStates" -> setSchedulingStates(bytes)
                "i18nResources" -> withCol { i18nResourcesRaw(bytes) }
                else -> throw IllegalArgumentException("Unhandled backend request: $methodName")
            }
        }

        uri.jsApiMethodName?.let { apiMethod ->
            return jsApi.handleJsApiRequest(
                apiMethod,
                bytes,
                returnDefaultValues = false,
            )
        }
        throw IllegalArgumentException("unhandled request: $uri")
    }

    private fun getSchedulingStatesWithContext(): ByteArray {
        val state = queueState ?: return ByteArray(0)
        return state
            .schedulingStatesWithContext()
            .toBuilder()
            .mergeStates(
                state.states
                    .toBuilder()
                    .mergeCurrent(
                        state.states.current
                            .toBuilder()
                            .setCustomData(state.topCard.customData)
                            .build(),
                    ).build(),
            ).build()
            .toByteArray()
    }

    private fun setSchedulingStates(bytes: ByteArray): ByteArray {
        val state = queueState
        if (state == null) {
            statesMutated = true
            return ByteArray(0)
        }
        val req = SetSchedulingStatesRequest.parseFrom(bytes)
        if (req.key == customSchedulingKey) {
            state.states = req.states
        }
        statesMutated = true
        return ByteArray(0)
    }

    private fun createWhiteboard() {
        val whiteboard =
            createInstance(this, true, this).also { whiteboard ->
                this.whiteboard = whiteboard
            }

        // We use the pen color of the selected deck at the time the whiteboard is enabled.
        // This is how all other whiteboard settings are
        val whiteboardPenColor = MetaDB.getWhiteboardPenColor(this, parentDid).fromPreferences()
        if (whiteboardPenColor != null) {
            whiteboard.penColor = whiteboardPenColor
        }
        whiteboard.onPaintColorChangeListener =
            OnPaintColorChangeListener { color ->
                MetaDB.storeWhiteboardPenColor(this@Reviewer, parentDid, currentTheme is DayTheme, color)
            }
        whiteboard.setOnTouchListener { v: View, event: MotionEvent? ->
            if (event == null) return@setOnTouchListener false
            // If the whiteboard is currently drawing, and triggers the system UI to show, we want to continue drawing.
            if (!whiteboard.isCurrentlyDrawing &&
                (
                    !showWhiteboard ||
                        (prefFullscreenReview && immersiveBarsVisible)
                )
            ) {
                // Bypass whiteboard listener when it's hidden or fullscreen immersive mode is temporarily suspended
                v.performClick()
                return@setOnTouchListener gestureDetector!!.onTouchEvent(event)
            }
            whiteboard.handleTouchEvent(event)
        }
    }

    // Show or hide the whiteboard
    private fun setWhiteboardVisibility(state: Boolean) {
        showWhiteboard = state
        MetaDB.storeWhiteboardVisibility(this, parentDid, state)
        if (state) {
            whiteboard!!.visibility = View.VISIBLE
            disableDrawerSwipe()
        } else {
            whiteboard!!.visibility = View.GONE
            if (!hasDrawerSwipeConflicts) {
                enableDrawerSwipe()
            }
        }
    }

    private fun disableDrawerSwipeOnConflicts() {
        if (gestureProcessor.isBound(Gesture.SWIPE_UP, Gesture.SWIPE_DOWN, Gesture.SWIPE_RIGHT)) {
            hasDrawerSwipeConflicts = true
            super.disableDrawerSwipe()
        }
    }

    private fun toggleAutoAdvance() {
        if (automaticAnswer.isDisabled) {
            Timber.i("Re-enabling auto advance")
            automaticAnswer.reEnable(isDisplayingAnswer)
            showSnackbar(TR.actionsAutoAdvanceActivated())
        } else {
            Timber.i("Disabling auto advance")
            automaticAnswer.disable()
            showSnackbar(TR.actionsAutoAdvanceDeactivated())
        }
    }

    override val currentCardId: CardId?
        get() = currentCard!!.id

    // region AnkiDroid Rafael: tela cheia (v84)
    // Some com a barra de cima do app e com as barras do Android (relogio e navegacao). As respostas continuam.
    // Para sair: o botao pequeno no canto de cima, a direita.
    private var rafaelBotaoSairTelaCheia: View? = null

    private fun rafaelAlternarTelaCheia() {
        val ligar = !sharedPrefs().getBoolean("rafaelTelaCheia", false)
        sharedPrefs().edit().putBoolean("rafaelTelaCheia", ligar).apply()
        rafaelAplicarTelaCheia()
        if (ligar) showSnackbar("Tela cheia: para sair, toque no \u2715 do canto de cima", Snackbar.LENGTH_LONG)
    }

    private fun rafaelAplicarTelaCheia() {
        val ligada = sharedPrefs().getBoolean("rafaelTelaCheia", false)
        if (!ligada && !rafaelTelaCheia) return
        val controle =
            androidx.core.view.WindowCompat
                .getInsetsController(window, window.decorView)
        if (ligada) {
            controle.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controle.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            controle.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        rafaelTelaCheia = ligada
        rafaelEsconderBarraDeCima(ligada)
        if (ligada && rafaelBotaoSairTelaCheia == null) {
            val d = resources.displayMetrics.density
            val botao =
                TextView(this).apply {
                    text = "\u2715"
                    textSize = 16f
                    gravity = android.view.Gravity.CENTER
                    setTextColor(android.graphics.Color.WHITE)
                    alpha = 0.45f
                    background =
                        android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.OVAL
                            setColor(android.graphics.Color.BLACK)
                        }
                    elevation = 32 * d
                    contentDescription = "Sair da tela cheia"
                    setOnClickListener { rafaelAlternarTelaCheia() }
                }
            val lado = (36 * d).toInt()
            addContentView(
                botao,
                android.widget.FrameLayout.LayoutParams(lado, lado, android.view.Gravity.TOP or android.view.Gravity.END).apply {
                    topMargin = (6 * d).toInt()
                    marginEnd = (6 * d).toInt()
                },
            )
            rafaelBotaoSairTelaCheia = botao
        }
        rafaelBotaoSairTelaCheia?.visibility = if (ligada) View.VISIBLE else View.GONE
    }
    // endregion

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus) rafaelAplicarTelaCheia()
        super.onWindowFocusChanged(hasFocus)
        // Restore full screen once we regain focus
        if (hasFocus) {
            delayedHide(INITIAL_HIDE_DELAY)
        } else {
            fullScreenHandler.removeMessages(0)
        }
    }

    /**
     * Whether or not dismiss note is available for current card and specified DismissType
     * @return true if there is another card of same note that could be dismissed
     */
    private fun suspendNoteAvailable(): Boolean {
        return if (currentCard == null) {
            false
        } else {
            getColUnsafe.db.queryScalar(
                "select 1 from cards where nid = ? and id != ? and queue != ${QueueType.Suspended.code} limit 1",
                currentCard!!.nid,
                currentCard!!.id,
            ) == 1
        }
        // whether there exists a sibling not buried.
    }

    private fun buryNoteAvailable(): Boolean {
        return if (currentCard == null) {
            false
        } else {
            getColUnsafe.db.queryScalar(
                "select 1 from cards where nid = ? and id != ? and queue >=  ${QueueType.New.code} limit 1",
                currentCard!!.nid,
                currentCard!!.id,
            ) == 1
        }
        // Whether there exists a sibling which is neither suspended nor buried
    }

    @VisibleForTesting(otherwise = VisibleForTesting.NONE)
    fun hasDrawerSwipeConflicts(): Boolean = hasDrawerSwipeConflicts

    override fun getCardDataForJsApi(): AnkiDroidJsAPI.CardDataForJsApi {
        val cardDataForJsAPI =
            AnkiDroidJsAPI.CardDataForJsApi().apply {
                newCardCount = queueState?.counts?.new ?: -1
                lrnCardCount = queueState?.counts?.lrn ?: -1
                revCardCount = queueState?.counts?.rev ?: -1
                nextTime1 = easeButton1!!.nextTime
                nextTime2 = easeButton2!!.nextTime
                nextTime3 = easeButton3!!.nextTime
                nextTime4 = easeButton4!!.nextTime
                eta = this@Reviewer.eta
            }
        return cardDataForJsAPI
    }

    companion object {
        /**
         * Bundle key for the deck id to review.
         */
        const val EXTRA_DECK_ID = "deckId"

        private const val KEY_PREVIOUS_CARD_ID = "key_previous_card_id"

        private const val REQUEST_AUDIO_PERMISSION = 0
        private const val ANIMATION_DURATION = 200

        // the default scrims of androidx.activity.EdgeToEdge, which it keeps private.
        // These are lazy for unit tests
        private val EDGE_TO_EDGE_LIGHT_SCRIM by lazy { Color.argb(0xe6, 0xff, 0xff, 0xff) }
        private val EDGE_TO_EDGE_DARK_SCRIM by lazy { Color.argb(0x80, 0x1b, 0x1b, 0x1b) }

        /**
         * With the system bars hidden, the answer buttons rest this far above the bottom
         * of the screen, clear of rounded corners.
         *
         * This constant comes from the AOSP gesture navigation bar inset
         * * 16dp before Android 13
         * * 24dp since Android 13 (use this - better for corner margins on all devices)
         *
         * Hardcoded: it's not feasible to obtain this in 3-button mode.
         */
        private val GESTURE_BAR_HEIGHT = 24.dp

        /** Default (500ms) time for action snackbars, such as undo, bury and suspend */
        const val ACTION_SNACKBAR_TIME = 500

        private val flagItemIds: Set<Int> = Flag.entries.map { it.id }.toSet()

        fun getIntent(context: Context): Intent =
            if (Prefs.isNewStudyScreenEnabled) {
                ReviewerFragment.getIntent(context)
            } else {
                Intent(context, Reviewer::class.java)
            }
    }

    override fun processAction(
        action: ViewerCommand,
        binding: ReviewerBinding,
    ): Boolean {
        if (binding.side != CardSide.BOTH && CardSide.fromAnswer(isDisplayingAnswer) != binding.side) return false
        val gesture = (binding.binding as? Binding.GestureInput)?.gesture
        return executeCommand(action, gesture)
    }
}

/** Runs [block] on a copy of this event, recycled afterwards */
private inline fun <T> MotionEvent.withCopy(block: (MotionEvent) -> T): T {
    val copy = MotionEvent.obtain(this)
    try {
        return block(copy)
    } finally {
        copy.recycle()
    }
}

/**
 * Offers [event] to the delegate, which takes it if its bounds contain the touch.
 * Given a copy: [TouchDelegate.onTouchEvent] rewrites the event's location to its view
 *
 * @return whether the delegate's view handled [event]: `false` if the touch is outside its bounds
 */
private fun TouchDelegate.takes(event: MotionEvent): Boolean = event.withCopy { onTouchEvent(it) }

/**
 * Explore by touch: forwards [event] to the delegate's view as [action], hovering it
 *
 * @return whether the delegate's view handled the hover
 */
@RequiresApi(Build.VERSION_CODES.Q)
private fun TouchDelegate.hovers(
    event: MotionEvent,
    action: Int,
): Boolean =
    event.withCopy { copy ->
        copy.action = action
        onTouchExplorationHoverEvent(copy)
    }

/**
 * [button]'s bounds, including insets:
 * * the inset area under the button (if touching the bottom; not the top row of large answer buttons)
 * * the sides of the button if it's at the far left/right of the answer area
 */
private fun ViewGroup.touchBoundsOf(button: View): Rect {
    val bounds = Rect()
    button.getDrawingRect(bounds)
    offsetDescendantRectToMyCoords(button, bounds)
    if (bounds.left <= paddingLeft) bounds.left = 0
    if (bounds.right >= width - paddingRight) bounds.right = width
    if (bounds.bottom >= height - paddingBottom) bounds.bottom = height
    return bounds
}

/** AnkiDroid Rafael: campo da nota onde fica a anotacao do que corrigir */
private const val CAMPO_CORRECAO = "Corre\u00e7\u00e3o"
