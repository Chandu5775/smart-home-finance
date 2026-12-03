package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AiChatTurn
import com.example.data.repository.AiFinanceRepository
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@OptIn(PublicPreviewAPI::class)
class AiAssistantViewModel(
    private val aiRepo: AiFinanceRepository = AiFinanceRepository()
) : ViewModel() {

    private val _chatTurns = MutableStateFlow<List<AiChatTurn>>(emptyList())
    val chatTurns: StateFlow<List<AiChatTurn>> = _chatTurns.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isLiveVoiceActive = MutableStateFlow(false)
    val isLiveVoiceActive: StateFlow<Boolean> = _isLiveVoiceActive.asStateFlow()

    private val _liveTranscripts = MutableStateFlow<List<String>>(emptyList())
    val liveTranscripts: StateFlow<List<String>> = _liveTranscripts.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var activeLiveSession: LiveSession? = null

    fun clearError() {
        _errorMessage.value = null
    }

    fun sendQuestion(financialContextSummary: String, question: String) {
        val clean = question.trim()
        if (clean.isEmpty() || _isLoading.value) return
        val historyBefore = _chatTurns.value
        _chatTurns.value = historyBefore + AiChatTurn(isUser = true, text = clean)
        _isLoading.value = true
        _streamingReply.value = ""
        _errorMessage.value = null

        viewModelScope.launch {
            try {
                var latest = ""
                aiRepo.streamAssistantReply(financialContextSummary, historyBefore, clean).collect { accumulated ->
                    latest = accumulated
                    _streamingReply.value = accumulated
                }
                if (latest.isNotBlank()) {
                    _chatTurns.value = _chatTurns.value + AiChatTurn(isUser = false, text = latest)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Assistant timed out", e)
                _errorMessage.value = "AI response timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Assistant error", e)
                _errorMessage.value = e.localizedMessage ?: "Failed to generate AI financial insight."
            } finally {
                _streamingReply.value = null
                _isLoading.value = false
            }
        }
    }

    fun speakMessage(text: String) {
        if (_isSpeaking.value) return
        _isSpeaking.value = true
        _errorMessage.value = null
        viewModelScope.launch {
            aiRepo.speakText(text)
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Text-to-speech playback failed."
                }
            _isSpeaking.value = false
        }
    }

    private var connectingLive = false

    fun startLiveVoice(financialContextSummary: String) {
        if (_isLiveVoiceActive.value || connectingLive) return
        connectingLive = true
        _errorMessage.value = null
        _liveTranscripts.value = listOf("Connecting to Gemini 3.8 Live voice advisor...")
        viewModelScope.launch {
            try {
                val session = aiRepo.startLiveVoiceSession(
                    financialContextSummary = financialContextSummary,
                    onTranscript = { userText, modelText ->
                        val updates = mutableListOf<String>()
                        if (!userText.isNullOrBlank()) updates.add("You: $userText")
                        if (!modelText.isNullOrBlank()) updates.add("Advisor: $modelText")
                        if (updates.isNotEmpty()) {
                            _liveTranscripts.value = (_liveTranscripts.value + updates).takeLast(20)
                        }
                    },
                    onSessionEnded = { reason ->
                        _isLiveVoiceActive.value = false
                        if (!reason.isNullOrBlank()) {
                            _liveTranscripts.value = _liveTranscripts.value + reason
                        }
                    }
                )
                activeLiveSession = session
                _isLiveVoiceActive.value = true
                _liveTranscripts.value = listOf("Live voice connected. Speak naturally about your household finances.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live voice connection failed", e)
                _isLiveVoiceActive.value = false
                _errorMessage.value = e.localizedMessage ?: "Unable to start Live voice session."
            } finally {
                connectingLive = false
            }
        }
    }

    fun stopLiveVoice() {
        viewModelScope.launch {
            try {
                activeLiveSession?.stopAudioConversation()
                activeLiveSession?.close()
            } catch (_: Exception) {
            } finally {
                activeLiveSession = null
                _isLiveVoiceActive.value = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            activeLiveSession?.stopAudioConversation()
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val TAG = "AiAssistantVM"
    }
}
