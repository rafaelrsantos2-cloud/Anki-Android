// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ichi2.utils.NetworkUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import java.net.HttpURLConnection
import java.net.URL

/**
 * AnkiDroid Rafael: "bastao" guardado no site. So o aparelho que esta com o bastao revisa;
 * celular e tablet se avisam por ele, sem depender de fechar o app.
 */
object RafaelBastao {
    private const val ENDERECO = "https://rodriguess.com.br/suplemento/bastao.php"
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    class Resposta(
        val ok: Boolean,
        val motivo: String,
        val mudou: Boolean,
        val de: String,
        val dono: String,
        val semInternet: Boolean,
        val ultimaResposta: Long,
    )

    private fun prefs(): SharedPreferences = PreferenceManager.getDefaultSharedPreferences(AnkiDroidApp.instance)

    internal fun chave(): String {
        val digitada = prefs().getString("rafaelBastaoChave", "").orEmpty().trim()
        if (digitada.isNotEmpty()) return digitada
        val contexto = AnkiDroidApp.instance
        val id = contexto.resources.getIdentifier("rafael_bastao_chave", "string", contexto.packageName)
        return if (id != 0) contexto.getString(id).trim() else ""
    }

    fun aparelho(): String =
        when (prefs().getString("rafaelBastaoAparelho", "auto")) {
            "celular" -> "celular"
            "tablet" -> "tablet"
            else -> if (AnkiDroidApp.instance.resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "celular"
        }

    fun ativo(): Boolean = prefs().getBoolean("rafaelBastaoAtivo", true) && chave().isNotEmpty() && isLoggedIn()

    /** ha respostas deste aparelho que o site ainda nao sabe que foram enviadas */
    var naoEnviado: Boolean
        get() = prefs().getBoolean("rafaelBastaoNaoEnviado", false)
        private set(v) = prefs().edit { putBoolean("rafaelBastaoNaoEnviado", v) }

    val modoSemInternet: Boolean
        get() = prefs().getBoolean("rafaelBastaoSemInternet", false)

    val semInternetDesdeMs: Long
        get() = prefs().getLong("rafaelBastaoSemInternetDesde", 0L)

    val respostasSemInternet: Int
        get() = prefs().getInt("rafaelBastaoSemInternetRespostas", 0)

    fun entrarSemInternet() {
        prefs().edit {
            putBoolean("rafaelBastaoSemInternet", true)
            putLong("rafaelBastaoSemInternetDesde", System.currentTimeMillis())
            putInt("rafaelBastaoSemInternetRespostas", 0)
        }
    }

    fun sairSemInternet() {
        prefs().edit {
            putBoolean("rafaelBastaoSemInternet", false)
            putInt("rafaelBastaoSemInternetRespostas", 0)
            putBoolean("rafaelBastaoNaoEnviado", false)
        }
    }

    /** Fala com o site. Nulo = nao conseguiu (sem internet ou site fora do ar). */
    suspend fun chamar(
        op: String,
        forcar: Boolean = false,
    ): Resposta? =
        withContext(Dispatchers.IO) {
            if (!NetworkUtils.isOnline) return@withContext null
            try {
                val conexao = URL(ENDERECO).openConnection() as HttpURLConnection
                try {
                    conexao.requestMethod = "POST"
                    conexao.connectTimeout = 6000
                    conexao.readTimeout = 6000
                    conexao.doOutput = true
                    conexao.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conexao.setRequestProperty("X-Bastao-Chave", chave())
                    val corpo =
                        JSONObject()
                            .put("op", op)
                            .put("aparelho", aparelho())
                            .put("forcar", forcar)
                            .toString()
                    conexao.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
                    val codigo = conexao.responseCode
                    val fluxo = if (codigo >= 400) conexao.errorStream else conexao.inputStream
                    val texto = fluxo?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val json = runCatching { JSONObject(texto) }.getOrNull()
                    if (json == null) {
                        Resposta(false, "resposta $codigo", false, "", "nenhum", false, 0L)
                    } else {
                        val estado = json.optJSONObject("estado")
                        Resposta(
                            ok = json.optBoolean("ok"),
                            motivo = json.optString("motivo"),
                            mudou = json.optBoolean("mudou"),
                            de = json.optString("de"),
                            dono = estado?.optString("aparelho") ?: "nenhum",
                            semInternet = estado?.optBoolean("sem_internet") ?: false,
                            ultimaResposta = estado?.optLong("ultima_resposta") ?: 0L,
                        )
                    }
                } finally {
                    conexao.disconnect()
                }
            } catch (e: Exception) {
                Timber.w(e, "bastao: %s falhou", op)
                null
            }
        }

    /** A cada resposta na revisao. So avisa o site na primeira depois de um envio. */
    fun registrarResposta() {
        if (modoSemInternet) {
            prefs().edit { putInt("rafaelBastaoSemInternetRespostas", respostasSemInternet + 1) }
            return
        }
        if (!ativo() || naoEnviado) return
        naoEnviado = true
        escopo.launch { chamar("atividade") }
    }

    /** Marca no site que este aparelho ja enviou tudo. */
    suspend fun soltar() {
        if (chamar("soltar") != null) naoEnviado = false
    }

    /** Depois de uma sincronizacao que deu certo com o app na tela */
    fun aposSincronizar() {
        if (!ativo() || modoSemInternet || !naoEnviado) return
        escopo.launch { soltar() }
    }

    /** Ao sair do app: espera a sincronizacao em segundo plano terminar e so entao solta o bastao */
    fun soltarQuandoEnviar(contexto: Context) {
        val pedido =
            OneTimeWorkRequestBuilder<RafaelSoltarWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        WorkManager.getInstance(contexto).enqueueUniqueWork("rafaelSoltarBastao", ExistingWorkPolicy.REPLACE, pedido)
    }
}

class RafaelSoltarWorker(
    contexto: Context,
    parametros: WorkerParameters,
) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        if (!RafaelBastao.ativo() || RafaelBastao.modoSemInternet) return Result.success()
        val auth = syncAuth() ?: return Result.success()
        // ate ~2 minutos: quando o AnkiWeb e este aparelho estiverem iguais, esta tudo enviado
        repeat(40) {
            val status = runCatching { CollectionManager.getBackend().syncStatus(auth) }.getOrNull()
            if (status != null &&
                status.required != anki.sync.SyncStatusResponse.Required.NORMAL_SYNC &&
                status.required != anki.sync.SyncStatusResponse.Required.FULL_SYNC
            ) {
                RafaelBastao.soltar()
                return Result.success()
            }
            delay(3000)
        }
        return Result.success()
    }
}
