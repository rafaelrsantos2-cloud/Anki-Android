// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki

import android.os.Handler
import android.os.Looper
import androidx.preference.PreferenceManager
import com.ichi2.utils.NetworkUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber
import java.net.HttpURLConnection
import java.net.URL

/**
 * AnkiDroid Rafael: o padrao dos botoes do anel JX-11 (qual botao faz o que) fica guardado no site do Rafael,
 * para o outro aparelho (tablet) pegar pronto, sem escolher tudo de novo.
 */
object RafaelAnelPadrao {
    private const val ENDERECO = "https://rodriguess.com.br/suplemento/anel_app.php"
    private const val PREFIXO = "rafaelAnel_"
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val principal = Handler(Looper.getMainLooper())

    private fun prefs() = PreferenceManager.getDefaultSharedPreferences(AnkiDroidApp.instance)

    /** o padrao deste aparelho: sinal do anel -> codigo da acao */
    fun local(): Map<String, String> =
        prefs()
            .all
            .filterKeys { it.startsWith(PREFIXO) }
            .mapNotNull { (chave, valor) -> (valor as? String)?.let { chave.removePrefix(PREFIXO) to it } }
            .toMap()

    private fun resumo(mapa: Map<String, String>) = mapa.toSortedMap().entries.joinToString("|") { it.key + "=" + it.value }

    private fun chamar(corpo: JSONObject): JSONObject? {
        val chave = RafaelBastao.chave()
        if (chave.isEmpty() || !NetworkUtils.isOnline) return null
        val conexao = URL(ENDERECO).openConnection() as HttpURLConnection
        try {
            conexao.requestMethod = "POST"
            conexao.connectTimeout = 8000
            conexao.readTimeout = 8000
            conexao.doOutput = true
            conexao.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conexao.setRequestProperty("X-Bastao-Chave", chave)
            conexao.outputStream.use { it.write(corpo.toString().toByteArray(Charsets.UTF_8)) }
            if (conexao.responseCode != 200) return null
            return JSONObject(conexao.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            conexao.disconnect()
        }
    }

    /** Manda o padrao deste aparelho para o site, se mudou desde o ultimo envio (ou sempre, com [forcar]) */
    fun salvar(
        forcar: Boolean = false,
        aoTerminar: ((Boolean) -> Unit)? = null,
    ) {
        val mapa = local()
        val texto = resumo(mapa)
        if (mapa.isEmpty() || (!forcar && prefs().getString("rafaelAnelEnviado", "") == texto)) {
            aoTerminar?.let { principal.post { it(mapa.isNotEmpty()) } }
            return
        }
        escopo.launch {
            val ok =
                try {
                    val padrao = JSONObject()
                    mapa.forEach { (sinal, acao) -> padrao.put(sinal, acao) }
                    val resposta = chamar(JSONObject().put("op", "salvar").put("aparelho", RafaelBastao.aparelho()).put("padrao", padrao))
                    resposta?.optBoolean("ok") == true
                } catch (e: Exception) {
                    Timber.w(e, "anel: nao salvou o padrao")
                    false
                }
            if (ok) prefs().edit().putString("rafaelAnelEnviado", texto).apply()
            aoTerminar?.let { principal.post { it(ok) } }
        }
    }

    /** Busca o padrao guardado no site. Devolve null se nao conseguiu falar com o site */
    fun ler(aoTerminar: (Map<String, String>?, String) -> Unit) {
        escopo.launch {
            var mapa: Map<String, String>? = null
            var origem = ""
            try {
                val resposta = chamar(JSONObject().put("op", "ler"))
                if (resposta?.optBoolean("ok") == true) {
                    val padrao = resposta.optJSONObject("padrao") ?: JSONObject()
                    mapa = padrao.keys().asSequence().associateWith { padrao.optString(it) }
                    origem = listOf(resposta.optString("aparelho"), resposta.optString("quando")).filter { it.isNotEmpty() }.joinToString(", ")
                }
            } catch (e: Exception) {
                Timber.w(e, "anel: nao leu o padrao")
            }
            principal.post { aoTerminar(mapa, origem) }
        }
    }

    /** Troca o padrao deste aparelho pelo [mapa] (so acoes que este app conhece). Devolve quantos botoes ficaram */
    fun aplicar(
        mapa: Map<String, String>,
        acoesValidas: Set<String>,
    ): Int {
        val bons = mapa.filter { it.key.isNotEmpty() && it.value in acoesValidas }
        if (bons.isEmpty()) return 0
        val editor = prefs().edit()
        prefs().all.keys.filter { it.startsWith(PREFIXO) }.forEach { editor.remove(it) }
        bons.forEach { (sinal, acao) -> editor.putString(PREFIXO + sinal, acao) }
        editor
            .putBoolean("rafaelAnelV62", true)
            .putBoolean("rafaelAnelJaTeve", true)
            .putString("rafaelAnelEnviado", resumo(bons))
            .apply()
        return bons.size
    }
}