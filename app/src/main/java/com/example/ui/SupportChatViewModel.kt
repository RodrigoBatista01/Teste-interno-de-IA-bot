package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiModelOption
import com.example.data.SolidconApp
import com.example.data.SupportChatService
import com.example.data.SupportMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "SupportChatViewModel"
private const val PROGRESS_DURATION_HYDROGEN_MS = 18_000
private const val PROGRESS_DURATION_LITE_MS = 8_000
private const val PROGRESS_FINISH_ANIM_MS = 350L
private const val PROGRESS_COMPLETE_HOLD_MS = 80L

sealed interface ChatStatus {
    data object Idle : ChatStatus
    data class Thinking(
        val label: String = "Digitando…",
        val isCompleting: Boolean = false,
        val expectedDurationMs: Int = PROGRESS_DURATION_HYDROGEN_MS
    ) : ChatStatus
    data class Error(val message: String) : ChatStatus
}

class SupportChatViewModel(
    private val chatService: SupportChatService
) : ViewModel() {

    private var nextId = 2L

    private val _selectedApp = MutableStateFlow<SolidconApp?>(null)
    val selectedApp: StateFlow<SolidconApp?> = _selectedApp.asStateFlow()

    private val _selectedModel = MutableStateFlow(chatService.getActiveModel())
    val selectedModel: StateFlow<AiModelOption> = _selectedModel.asStateFlow()

    private val _autoSwitchNotice = MutableStateFlow<String?>(null)
    val autoSwitchNotice: StateFlow<String?> = _autoSwitchNotice.asStateFlow()

    private val _messages = MutableStateFlow<List<SupportMessage>>(emptyList())
    val messages: StateFlow<List<SupportMessage>> = _messages.asStateFlow()

    private val _status = MutableStateFlow<ChatStatus>(ChatStatus.Idle)
    val status: StateFlow<ChatStatus> = _status.asStateFlow()

    private var activeJob: Job? = null

    init {
        // Pre-build the local Solidcon RAG index quietly in background right after launch
        viewModelScope.launch {
            try {
                chatService.warmupIndex()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Background knowledge base warmup failed", e)
            }
        }
    }

    fun selectModel(option: AiModelOption) {
        _selectedModel.value = option
        chatService.setActiveModel(option)
        _autoSwitchNotice.value = null
    }

    fun dismissAutoSwitchNotice() {
        _autoSwitchNotice.value = null
    }

    fun selectApp(app: SolidconApp) {
        stopGeneration()
        _selectedApp.value = app
        nextId = 2L
        _messages.value = listOf(
            SupportMessage(
                id = 1L,
                fromUser = false,
                text = app.mensagemBoasVindas,
                quickOptions = app.sugestoesIniciais
            )
        )
    }

    fun clearSelectedApp() {
        stopGeneration()
        _selectedApp.value = null
        _messages.value = emptyList()
    }

    fun sendMessage(rawText: String) {
        val currentApp = _selectedApp.value ?: return
        val question = rawText.trim()
        if (question.isEmpty()) return
        if (_status.value is ChatStatus.Thinking) return

        val historySnapshot = _messages.value.drop(1) // Exclude static greeting from API history
        val modelSnapshot = _selectedModel.value
        val progressDurationMs = if (modelSnapshot == AiModelOption.FLASH_LITE) {
            PROGRESS_DURATION_LITE_MS
        } else {
            PROGRESS_DURATION_HYDROGEN_MS
        }

        val userMsg = SupportMessage(id = nextId++, fromUser = true, text = question)
        _messages.update { it + userMsg }

        activeJob = viewModelScope.launch {
            _status.value = ChatStatus.Thinking(
                label = "Digitando…",
                isCompleting = false,
                expectedDurationMs = progressDurationMs
            )
            try {
                val parsed = chatService.generateReply(
                    selectedApp = currentApp,
                    modelOption = modelSnapshot,
                    question = question,
                    recentHistory = historySnapshot,
                    onFailover = { from, to ->
                        // Sticky failover: mantém o Flash Lite selecionado para as próximas perguntas
                        if (from == AiModelOption.HYDROGEN && to == AiModelOption.FLASH_LITE) {
                            _selectedModel.value = to
                            _autoSwitchNotice.value =
                                "Modo rápido (${to.fullLabel}) ativado automaticamente"
                        }
                        val currentDuration = (_status.value as? ChatStatus.Thinking)?.expectedDurationMs
                            ?: progressDurationMs
                        _status.value = ChatStatus.Thinking(
                            label = "Alternando para ${to.fullLabel}…",
                            isCompleting = false,
                            expectedDurationMs = currentDuration
                        )
                    }
                )
                if (parsed.text.isNotBlank() || parsed.quickOptions.isNotEmpty()) {
                    val replyText = parsed.text.ifBlank {
                        "Escolha uma das opções abaixo para eu te ajudar:"
                    }
                    // Acelera a barra até 100% (~350ms) e aguarda ~80ms antes de revelar a resposta
                    val thinking = _status.value as? ChatStatus.Thinking
                    _status.value = ChatStatus.Thinking(
                        label = thinking?.label ?: "Digitando…",
                        isCompleting = true,
                        expectedDurationMs = thinking?.expectedDurationMs ?: progressDurationMs
                    )
                    delay(PROGRESS_FINISH_ANIM_MS + PROGRESS_COMPLETE_HOLD_MS)

                    _messages.update {
                        it + SupportMessage(
                            id = nextId++,
                            fromUser = false,
                            text = replyText,
                            quickOptions = parsed.quickOptions
                        )
                    }
                    _status.value = ChatStatus.Idle
                } else {
                    _status.value = ChatStatus.Error("Não consegui gerar uma resposta agora. Tente novamente.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat request timed out", e)
                _status.value = ChatStatus.Error("A resposta demorou demais. Tente perguntar novamente.")
            } catch (e: CancellationException) {
                _status.value = ChatStatus.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat request failed", e)
                val baseError = e.localizedMessage ?: "Não foi possível responder agora. Verifique sua conexão."
                val detailedError = if ("app check" in baseError.lowercase()) {
                    val diag = com.example.firebase.diagnoseAppCheckFailure()
                    "$baseError ($diag)"
                } else {
                    baseError
                }
                _status.value = ChatStatus.Error(detailedError)
            }
        }
    }

    fun stopGeneration() {
        activeJob?.cancel()
        activeJob = null
        _status.value = ChatStatus.Idle
    }

    fun dismissError() {
        if (_status.value is ChatStatus.Error) {
            _status.value = ChatStatus.Idle
        }
    }

    fun resetConversation() {
        val currentApp = _selectedApp.value ?: return
        selectApp(currentApp)
    }
}
