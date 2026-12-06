// AnkiDroid Rafael: marcacoes da S Pen gravadas no card.
// A caneta risca; o dedo continua rolando e tocando. Cada risco fica preso ao trecho do card onde comecou
// (paragrafo, item, celula, caixa recolhivel), entao acompanha o texto quando as caixas abrem e fecham.
// Fica em _tinta_<cid>.json na pasta de midia (sincroniza com a midia). Botao da caneta = apagar riscos.
(function () {
    if (window.rafaelTinta) { return; }
    var NS = 'http://www.w3.org/2000/svg';
    var COR = '#e53935';
    var ESPESSURA = 2.4;
    var SELETOR = 'summary,li,p,td,th,blockquote,h1,h2,h3,h4,h5,h6,details,div';
    var dados = { q: {}, a: {} };
    var cid = '';
    var lado = 'q';
    var caneta = false;
    var apagando = false;
    var atual = null;
    var temporizador = null;
    var botao = null;

    function raiz() { return document.getElementById('qa') || document.body; }

    function hash(s) {
        var h = 5381;
        for (var i = 0; i < s.length; i++) { h = ((h << 5) + h + s.charCodeAt(i)) | 0; }
        return (h >>> 0).toString(36);
    }

    function base(el) {
        return el.tagName.toLowerCase() + '|' + hash((el.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 80));
    }

    // chave -> elemento, na ordem do documento (o numero no fim separa trechos de texto igual)
    function mapa() {
        var r = raiz();
        var lista = r.querySelectorAll(SELETOR);
        var conta = {};
        var chaves = [];
        for (var i = 0; i < lista.length; i++) {
            var b = base(lista[i]);
            conta[b] = (conta[b] || 0) + 1;
            chaves.push([b + '|' + (conta[b] - 1), lista[i]]);
        }
        chaves.push(['raiz', r]);
        return chaves;
    }

    function chaveDe(el) {
        var m = mapa();
        for (var i = 0; i < m.length; i++) { if (m[i][1] === el) { return m[i][0]; } }
        return null;
    }

    function svgDe(el) {
        var s = el.__tinta;
        if (s && s.parentNode === el) { return s; }
        if (getComputedStyle(el).position === 'static') { el.style.position = 'relative'; }
        s = document.createElementNS(NS, 'svg');
        s.setAttribute('class', 'rafael-tinta');
        s.style.cssText = 'position:absolute;left:0;top:0;width:100%;height:100%;overflow:visible;pointer-events:none;z-index:5';
        el.appendChild(s);
        el.__tinta = s;
        return s;
    }

    function caminho(pontos, largura) {
        var d = '';
        for (var i = 0; i + 1 < pontos.length; i += 2) {
            d += (i ? 'L' : 'M') + (pontos[i] * largura).toFixed(1) + ' ' + (pontos[i + 1] * largura).toFixed(1);
        }
        if (pontos.length === 2) { d += 'l0.1 0'; }
        return d;
    }

    function desenhar(el, chave, risco) {
        var p = document.createElementNS(NS, 'path');
        p.setAttribute('fill', 'none');
        p.setAttribute('stroke', risco.c || COR);
        p.setAttribute('stroke-width', ESPESSURA);
        p.setAttribute('stroke-linecap', 'round');
        p.setAttribute('stroke-linejoin', 'round');
        p.setAttribute('d', caminho(risco.p, el.getBoundingClientRect().width || 1));
        p.__risco = risco;
        p.__chave = chave;
        p.__el = el;
        svgDe(el).appendChild(p);
        return p;
    }

    function redesenhar() {
        var velhos = document.querySelectorAll('svg.rafael-tinta');
        for (var i = 0; i < velhos.length; i++) { velhos[i].parentNode.removeChild(velhos[i]); }
        var guardados = dados[lado] || {};
        var m = mapa();
        for (var j = 0; j < m.length; j++) {
            var riscos = guardados[m[j][0]];
            if (!riscos) { continue; }
            for (var k = 0; k < riscos.length; k++) { desenhar(m[j][1], m[j][0], riscos[k]); }
        }
        atualizarBotao();
    }

    function temRiscos() {
        var g = dados[lado] || {};
        for (var k in g) { if (g[k] && g[k].length) { return true; } }
        return false;
    }

    function vazio() {
        for (var l in dados) { for (var k in dados[l]) { if (dados[l][k] && dados[l][k].length) { return false; } } }
        return true;
    }

    function salvarJa() {
        temporizador = null;
        try { window.RafaelTinta.salvar(cid, vazio() ? '' : JSON.stringify(dados)); } catch (e) { }
    }

    function salvar() {
        if (temporizador) { clearTimeout(temporizador); }
        temporizador = setTimeout(salvarJa, 700);
        atualizarBotao();
    }

    // botao discreto para apagar todas as marcacoes deste lado (dois toques)
    function atualizarBotao() {
        if (!temRiscos()) {
            if (botao && botao.parentNode) { botao.parentNode.removeChild(botao); }
            botao = null;
            return;
        }
        if (botao) { return; }
        botao = document.createElement('a');
        botao.href = '#';
        botao.textContent = '\u2715 riscos';
        botao.style.cssText = 'position:fixed;left:6px;bottom:6px;z-index:50;font:12px sans-serif;padding:3px 8px;border-radius:10px;' +
            'background:rgba(120,120,120,.55);color:#fff;text-decoration:none';
        var armado = 0;
        botao.addEventListener('click', function (e) {
            e.preventDefault();
            e.stopPropagation();
            if (Date.now() - armado < 3000) {
                dados[lado] = {};
                redesenhar();
                salvar();
                return;
            }
            armado = Date.now();
            botao.textContent = 'Apagar os riscos? Toque de novo';
            botao.style.background = 'rgba(229,57,53,.9)';
            setTimeout(function () {
                if (botao) { botao.textContent = '\u2715 riscos'; botao.style.background = 'rgba(120,120,120,.55)'; }
            }, 3000);
        });
        document.body.appendChild(botao);
    }

    function apagarPerto(x, y) {
        var caminhos = document.querySelectorAll('svg.rafael-tinta path');
        var mudou = false;
        for (var i = 0; i < caminhos.length; i++) {
            var p = caminhos[i];
            if (!p.__risco) { continue; }
            var r = p.__el.getBoundingClientRect();
            var w = r.width || 1;
            var pts = p.__risco.p;
            for (var j = 0; j + 1 < pts.length; j += 2) {
                var dx = r.left + pts[j] * w - x;
                var dy = r.top + pts[j + 1] * w - y;
                if (dx * dx + dy * dy < 196) {
                    var lista = (dados[lado] || {})[p.__chave] || [];
                    var k = lista.indexOf(p.__risco);
                    if (k >= 0) { lista.splice(k, 1); }
                    p.parentNode.removeChild(p);
                    mudou = true;
                    break;
                }
            }
        }
        if (mudou) { salvar(); }
    }

    function ponto(e) {
        var r = atual.el.getBoundingClientRect();
        var w = atual.largura;
        atual.risco.p.push(Math.round((e.clientX - r.left) / w * 10000) / 10000, Math.round((e.clientY - r.top) / w * 10000) / 10000);
    }

    document.addEventListener('pointerdown', function (e) {
        if (e.pointerType !== 'pen') { caneta = false; return; }
        if (botao && e.target === botao) { caneta = false; return; }
        caneta = true;
        apagando = (e.buttons & 34) !== 0 || e.button === 2 || e.button === 5;
        if (apagando) { apagarPerto(e.clientX, e.clientY); return; }
        var r = raiz();
        var el = e.target && e.target.closest ? e.target.closest(SELETOR) : null;
        if (!el || !r.contains(el)) { el = r; }
        var chave = chaveDe(el);
        if (!chave) { el = r; chave = 'raiz'; }
        atual = { el: el, chave: chave, risco: { p: [], c: COR }, largura: el.getBoundingClientRect().width || 1, alvo: e.target, x: e.clientX, y: e.clientY, andou: false };
        ponto(e);
        atual.path = desenhar(el, chave, atual.risco);
    }, true);

    document.addEventListener('pointermove', function (e) {
        if (!caneta || e.pointerType !== 'pen') { return; }
        if (apagando) { apagarPerto(e.clientX, e.clientY); return; }
        if (!atual) { return; }
        var lote = e.getCoalescedEvents ? e.getCoalescedEvents() : null;
        if (lote && lote.length) { for (var i = 0; i < lote.length; i++) { ponto(lote[i]); } } else { ponto(e); }
        if (Math.abs(e.clientX - atual.x) > 4 || Math.abs(e.clientY - atual.y) > 4) { atual.andou = true; }
        atual.path.setAttribute('d', caminho(atual.risco.p, atual.largura));
    }, true);

    function fim(e) {
        if (e.pointerType !== 'pen') { return; }
        var a = atual;
        atual = null;
        setTimeout(function () { caneta = false; }, 0);
        if (apagando) { apagando = false; return; }
        if (!a) { return; }
        if (!a.andou) {
            // so encostou a caneta: vale como toque (abre caixa, segue link)
            if (a.path.parentNode) { a.path.parentNode.removeChild(a.path); }
            if (a.alvo && a.alvo.click) { a.alvo.click(); }
            return;
        }
        if (!dados[lado]) { dados[lado] = {}; }
        if (!dados[lado][a.chave]) { dados[lado][a.chave] = []; }
        dados[lado][a.chave].push(a.risco);
        salvar();
    }
    document.addEventListener('pointerup', fim, true);
    document.addEventListener('pointercancel', fim, true);

    // com a caneta, a pagina nao rola nem seleciona texto
    function segurar(e) { if (caneta && e.cancelable) { e.preventDefault(); } }
    document.addEventListener('touchstart', segurar, { passive: false, capture: true });
    document.addEventListener('touchmove', segurar, { passive: false, capture: true });

    window.addEventListener('resize', function () { if (cid) { redesenhar(); } });
    window.addEventListener('pagehide', function () { if (temporizador) { clearTimeout(temporizador); salvarJa(); } });

    window.rafaelTinta = {
        iniciar: function (novoCid, novoLado) {
            cid = String(novoCid);
            lado = novoLado === 'a' ? 'a' : 'q';
            dados = { q: {}, a: {} };
            try {
                var texto = window.RafaelTinta.carregar(cid);
                if (texto) {
                    var lido = JSON.parse(texto);
                    if (lido && typeof lido === 'object') { dados = { q: lido.q || {}, a: lido.a || {} }; }
                }
            } catch (e) { }
            redesenhar();
        }
    };
})();
