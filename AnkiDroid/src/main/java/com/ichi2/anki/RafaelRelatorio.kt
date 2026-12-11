// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki

import com.ichi2.utils.NetworkUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * AnkiDroid Rafael: os erros que aparecem na tela (e quando o app fecha sozinho) vao para o site do Rafael,
 * e nao para a equipe do AnkiDroid. Ficam guardados no aparelho ate haver internet.
 */
object RafaelRelatorio {
    private const val ENDERECO = "https://rodriguess.com.br/suplemento/erro_app.php"
    private const val VERSAO = "v64"
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val trava = Any()

    /** contador e hora do ultimo sinal do anel (teste do JX-11) */
    var sinaisDoAnel = 0
    var ultimoSinalDoAnel = 0L

    private fun arquivo() = File(AnkiDroidApp.instance.filesDir, "rafael_erros.txt")

    private fun guardar(
        titulo: String,
        erro: Throwable?,
    ) {
        try {
            val quando = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ROOT).format(Date())
            val texto =
                buildString {
                    append("[$quando] ${RafaelBastao.aparelho()} $VERSAO: $titulo\n")
                    if (erro != null) {
                        append(
                            android.util.Log
                                .getStackTraceString(erro)
                                .take(8000),
                        ).append('\n')
                    }
                }
            synchronized(trava) { arquivo().appendText(texto) }
        } catch (e: Exception) {
            Timber.w(e, "relatorio: nao guardou")
        }
    }

    /** Guarda o erro e tenta enviar na hora */
    fun registrar(
        titulo: String,
        erro: Throwable? = null,
    ) {
        guardar(titulo, erro)
        enviarPendentes()
    }

    fun enviarPendentes() {
        escopo.launch {
            try {
                enviar()
            } catch (e: Exception) {
                Timber.w(e, "relatorio: nao enviou")
            }
        }
    }

    private fun enviar() {
        synchronized(trava) {
            val f = arquivo()
            if (!f.exists() || f.length() == 0L || !NetworkUtils.isOnline) return
            val chave = RafaelBastao.chave()
            if (chave.isEmpty()) return
            val conexao = URL(ENDERECO).openConnection() as HttpURLConnection
            try {
                conexao.requestMethod = "POST"
                conexao.connectTimeout = 8000
                conexao.readTimeout = 8000
                conexao.doOutput = true
                conexao.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conexao.setRequestProperty("X-Bastao-Chave", chave)
                val corpo =
                    JSONObject()
                        .put("op", "enviar")
                        .put("aparelho", RafaelBastao.aparelho())
                        .put("texto", f.readText().takeLast(60000))
                        .toString()
                conexao.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
                if (conexao.responseCode == 200) f.delete()
            } finally {
                conexao.disconnect()
            }
        }
    }

    /** Quando o app fecha sozinho: guarda o motivo e envia na proxima abertura */
    fun instalar() {
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { linha, erro ->
            guardar("O APP FECHOU SOZINHO", erro)
            anterior?.uncaughtException(linha, erro)
        }
        enviarPendentes()
    }
}
