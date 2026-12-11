// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.TaskStackBuilder
import androidx.lifecycle.lifecycleScope
import anki.import_export.ImportCsvRequest
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.settings.Prefs
import com.ichi2.anki.ui.windows.reviewer.ReviewerFragment
import com.ichi2.anki.web.HttpFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import timber.log.Timber
import java.io.File

/**
 * AnkiDroid Rafael: certo/errado do site direto no Anki (so treino).
 *
 * ankirafael://ce?id=<codigo de 32 letras>
 *
 * A tela de certo/errado do site guarda a selecao (arquivo de texto .tsv) e chama este link. Aqui o app busca
 * o arquivo, importa no baralho que o arquivo indica ("00.Treino CE::...") com o tipo de nota
 * "Certo/Errado (Concurso)" (que ja vem na colecao pela sincronizacao) e abre a revisao.
 * Importar de novo nao duplica: a 1a coluna do arquivo e o identificador da nota.
 */
class RafaelCeActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        if (uri == null) {
            finish()
            return
        }
        lifecycleScope.launch { importarEAbrir(uri) }
    }

    private suspend fun importarEAbrir(uri: Uri) {
        val id = uri.getQueryParameter("id")?.trim().orEmpty()
        if (!Regex("^[0-9a-f]{32}$").matches(id)) {
            aviso("O link do certo/errado veio sem o c\u00f3digo")
            abrirListaDeBaralhos()
            return
        }
        val texto =
            try {
                withContext(Dispatchers.IO) { baixar(ENDERECO + id) }
            } catch (e: Exception) {
                Timber.w(e, "certo/errado do site: falhou ao buscar")
                null
            }
        if (texto == null || !texto.startsWith("#separator:tab")) {
            aviso("N\u00e3o consegui buscar as afirma\u00e7\u00f5es no site (sem internet?)")
            abrirListaDeBaralhos()
            return
        }
        val nome =
            texto
                .lineSequence()
                .take(8)
                .firstOrNull { it.startsWith("#deck:") }
                ?.substring(6)
                ?.trim()
                .orEmpty()
        if (nome.isEmpty()) {
            aviso("O arquivo do site veio sem o nome do baralho")
            abrirListaDeBaralhos()
            return
        }
        val resultado =
            try {
                val arquivo = File(cacheDir, "treino-ce.tsv")
                withContext(Dispatchers.IO) { arquivo.writeText(texto, Charsets.UTF_8) }
                withCol {
                    if (notetypes.byName(TIPO) == null) {
                        return@withCol Resultado.erro("Falta o tipo de nota \"$TIPO\". Sincronize o AnkiDroid uma vez e tente de novo.")
                    }
                    val meta = getCsvMetadata(arquivo.absolutePath, null)
                    importCsv(
                        ImportCsvRequest
                            .newBuilder()
                            .setPath(arquivo.absolutePath)
                            .setMetadata(meta)
                            .build(),
                    )
                    val did = decks.idForName(nome) ?: return@withCol Resultado.erro("Importei, mas n\u00e3o achei o baralho \"$nome\"")
                    decks.select(did)
                    Resultado(did, findCards("did:$did").size, null)
                }
            } catch (e: Exception) {
                Timber.w(e, "certo/errado do site: falhou ao importar")
                Resultado.erro("N\u00e3o consegui importar: ${e.message ?: e.javaClass.simpleName}")
            }
        if (resultado.erro != null) {
            aviso(resultado.erro)
            abrirListaDeBaralhos()
            return
        }
        if (resultado.cards == 0) {
            aviso("Nenhuma afirma\u00e7\u00e3o entrou no baralho")
            abrirListaDeBaralhos()
            return
        }
        aviso("${nome.substringAfter("::")}: ${resultado.cards} afirma\u00e7\u00f5es")
        val revisao =
            if (Prefs.isNewStudyScreenEnabled) {
                ReviewerFragment.getIntent(this)
            } else {
                Intent(this, Reviewer::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        TaskStackBuilder
            .create(applicationContext)
            .addNextIntent(Intent(this, DeckPicker::class.java))
            .addNextIntent(revisao)
            .startActivities()
        finish()
    }

    private fun baixar(endereco: String): String? {
        val pedido =
            Request
                .Builder()
                .url(endereco)
                .get()
                .build()
        HttpFetcher.getOkHttpBuilder(false).build().newCall(pedido).execute().use { resposta ->
            if (resposta.code != 200) return null
            return resposta.body.string()
        }
    }

    private fun abrirListaDeBaralhos() {
        startActivity(Intent(this, DeckPicker::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    private fun aviso(texto: String) {
        Toast.makeText(applicationContext, texto, Toast.LENGTH_LONG).show()
    }

    private class Resultado(
        val did: Long,
        val cards: Int,
        val erro: String?,
    ) {
        companion object {
            fun erro(texto: String) = Resultado(0, 0, texto)
        }
    }

    companion object {
        const val TIPO = "Certo/Errado (Concurso)"
        const val ENDERECO = "https://rodriguess.com.br/suplemento/ce_pacote.php?id="
    }
}
