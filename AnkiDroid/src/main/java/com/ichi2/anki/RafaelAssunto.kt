// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki

import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.widget.doAfterTextChanged
import androidx.preference.PreferenceManager
import com.google.android.material.snackbar.Snackbar
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.observability.undoableOp
import com.ichi2.anki.snackbar.showSnackbar
import com.ichi2.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer

/**
 * AnkiDroid Rafael: assunto do card (tag tema::) trocado na revisao.
 * A lista vem do site (suplemento/assuntos_app.php, mesma chave do bastao), fica guardada no aparelho
 * e e atualizada uma vez por dia. E por essa tag que o julgado aparece no Certeiro e na Academia do erro.
 */
object RafaelAssuntos {
    private const val ENDERECO = "https://rodriguess.com.br/suplemento/assuntos_app.php"
    private const val UM_DIA = 24L * 60 * 60 * 1000

    data class Item(
        val a: String,
        val t: String,
        val mat: String,
        val tag: String,
    ) {
        /** segundo pedaco da tag (tema::<materia>::assunto), para agrupar por materia */
        val chaveMat: String get() = tag.split("::").getOrNull(1).orEmpty().lowercase()
    }

    private fun prefs() = PreferenceManager.getDefaultSharedPreferences(AnkiDroidApp.instance)

    private fun arquivo() = File(AnkiDroidApp.instance.filesDir, "rafael_assuntos.json")

    suspend fun carregar(): List<Item> =
        withContext(Dispatchers.IO) {
            val idade = System.currentTimeMillis() - prefs().getLong("rafaelAssuntosData", 0L)
            if ((idade > UM_DIA || !arquivo().exists()) && NetworkUtils.isOnline) baixar()
            ler()
        }

    private fun baixar() {
        try {
            val conexao = URL(ENDERECO).openConnection() as HttpURLConnection
            try {
                conexao.connectTimeout = 8000
                conexao.readTimeout = 8000
                conexao.setRequestProperty("X-Bastao-Chave", RafaelBastao.chave())
                if (conexao.responseCode != 200) return
                val json = JSONObject(conexao.inputStream.bufferedReader().use { it.readText() })
                val itens = json.optJSONArray("itens") ?: return
                if (itens.length() == 0) return
                arquivo().writeText(itens.toString())
                prefs().edit { putLong("rafaelAssuntosData", System.currentTimeMillis()) }
            } finally {
                conexao.disconnect()
            }
        } catch (e: Exception) {
            Timber.w(e, "assuntos: nao baixou")
        }
    }

    private fun ler(): List<Item> =
        try {
            val lista = JSONArray(arquivo().takeIf { it.exists() }?.readText() ?: "[]")
            (0 until lista.length())
                .mapNotNull { i ->
                    val o = lista.optJSONObject(i) ?: return@mapNotNull null
                    val tag = o.optString("tag")
                    if (!tag.startsWith("tema::")) return@mapNotNull null
                    Item(o.optString("a"), o.optString("t").ifEmpty { tag }, o.optString("mat"), tag)
                }
        } catch (e: Exception) {
            Timber.w(e, "assuntos: lista guardada ilegivel")
            emptyList()
        }

    fun recentes(): List<String> =
        prefs()
            .getString("rafaelAssuntosRecentes", "")
            .orEmpty()
            .split("\n")
            .filter { it.isNotBlank() }

    fun usar(tag: String) {
        val nova = (listOf(tag) + recentes().filter { !it.equals(tag, ignoreCase = true) }).take(5)
        prefs().edit { putString("rafaelAssuntosRecentes", nova.joinToString("\n")) }
    }

    fun normalizar(s: String): String =
        Normalizer
            .normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
}

/** Linha da lista do dialogo: cabecalho (sem acao), "outras materias" (abre/fecha) ou uma escolha */
private class LinhaAssunto(
    val texto: String,
    val item: RafaelAssuntos.Item? = null,
    val semAssunto: Boolean = false,
    val alternaOutras: Boolean = false,
)

fun Reviewer.rafaelAbrirAssunto() {
    val card = currentCard ?: return
    launchCatchingTask {
        val itens = RafaelAssuntos.carregar()
        if (itens.isEmpty()) {
            showSnackbar("N\u00e3o consegui baixar a lista de assuntos (sem internet?)", Snackbar.LENGTH_LONG)
            return@launchCatchingTask
        }
        val porTag = itens.associateBy { it.tag.lowercase() }
        val note = withCol { getNote(card.nid) }
        val atuais = note.tags.mapNotNull { porTag[it.lowercase()] }
        val atual = atuais.firstOrNull()
        val materia =
            note.tags
                .firstOrNull { it.lowercase().startsWith("materia::") }
                ?.split("::")
                ?.getOrNull(1)
                ?.lowercase()
                ?: atual?.chaveMat
                ?: ""
        val daMateria = itens.filter { it.chaveMat == materia }
        val outras = itens.filter { it.chaveMat != materia }
        val recentes = RafaelAssuntos.recentes().mapNotNull { porTag[it.lowercase()] }

        val d = resources.displayMetrics.density
        val caixa =
            LinearLayout(this@rafaelAbrirAssunto).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((20 * d).toInt(), (8 * d).toInt(), (20 * d).toInt(), 0)
            }
        caixa.addView(
            TextView(this@rafaelAbrirAssunto).apply {
                text = "Atual: " + (if (atuais.isEmpty()) "sem assunto" else atuais.joinToString(" \u00b7 ") { it.t })
                textSize = 15f
                setPadding(0, 0, 0, (6 * d).toInt())
            },
        )
        val busca =
            EditText(this@rafaelAbrirAssunto).apply {
                hint = "Buscar assunto"
                isSingleLine = true
            }
        caixa.addView(busca)
        val lista = ListView(this@rafaelAbrirAssunto)
        caixa.addView(lista, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.55f).toInt()))

        var outrasAbertas = false
        var linhas = listOf<LinhaAssunto>()

        fun rotulo(i: RafaelAssuntos.Item): String = (if (atuais.contains(i)) "\u2713 " else "   ") + i.t

        fun montar() {
            val filtro = RafaelAssuntos.normalizar(busca.text.toString().trim())
            val nova = mutableListOf<LinhaAssunto>()
            if (filtro.isEmpty()) {
                nova += LinhaAssunto("\u2715  Sem assunto", semAssunto = true)
                if (recentes.isNotEmpty()) {
                    nova += LinhaAssunto("\u2014 RECENTES \u2014")
                    recentes.forEach { nova += LinhaAssunto(rotulo(it), it) }
                }
                nova += LinhaAssunto("\u2014 ${(daMateria.firstOrNull()?.mat ?: "MAT\u00c9RIA").uppercase()} \u2014")
                daMateria.forEach { nova += LinhaAssunto(rotulo(it), it) }
                nova += LinhaAssunto((if (outrasAbertas) "\u25be" else "\u25b8") + "  Outras mat\u00e9rias (${outras.size})", alternaOutras = true)
                if (outrasAbertas) {
                    outras.groupBy { it.mat }.forEach { (mat, grupo) ->
                        nova += LinhaAssunto("\u2014 ${mat.uppercase()} \u2014")
                        grupo.forEach { nova += LinhaAssunto(rotulo(it), it) }
                    }
                }
            } else {
                val achados =
                    itens
                        .filter { RafaelAssuntos.normalizar(it.t + " " + it.mat + " " + it.tag).contains(filtro) }
                        .sortedBy { if (it.chaveMat == materia) 0 else 1 }
                if (RafaelAssuntos.normalizar("sem assunto").contains(filtro)) nova += LinhaAssunto("\u2715  Sem assunto", semAssunto = true)
                achados.forEach { nova += LinhaAssunto(rotulo(it) + if (it.chaveMat != materia) "  (${it.mat})" else "", it) }
                if (achados.isEmpty()) nova += LinhaAssunto("Nenhum assunto com esse texto")
            }
            linhas = nova
            lista.adapter = ArrayAdapter(this@rafaelAbrirAssunto, android.R.layout.simple_list_item_1, nova.map { it.texto })
        }
        montar()
        busca.doAfterTextChanged { montar() }

        val dialogo =
            AlertDialog
                .Builder(this@rafaelAbrirAssunto)
                .setTitle("\uD83D\uDDC2 Assunto do card")
                .setView(caixa)
                .setNegativeButton(R.string.dialog_cancel, null)
                .show()

        lista.setOnItemClickListener { _, _, posicao, _ ->
            val linha = linhas.getOrNull(posicao) ?: return@setOnItemClickListener
            when {
                linha.alternaOutras -> {
                    outrasAbertas = !outrasAbertas
                    montar()
                }
                linha.item != null || linha.semAssunto -> {
                    dialogo.dismiss()
                    val escolhido = linha.item
                    launchCatchingTask {
                        undoableOp(this@rafaelAbrirAssunto) {
                            val n = getNote(card.nid)
                            // tira so as tags tema:: que sao assuntos da lista; as outras tags ficam como estao
                            n.tags.filter { porTag.containsKey(it.lowercase()) }.forEach { n.removeTag(it) }
                            if (escolhido != null) n.addTag(escolhido.tag)
                            updateNote(n)
                        }
                        if (escolhido != null) RafaelAssuntos.usar(escolhido.tag)
                        showSnackbar(
                            if (escolhido != null) "Assunto: ${escolhido.t}" else "Assunto removido",
                            Snackbar.LENGTH_SHORT,
                        )
                    }
                }
            }
        }
    }
}