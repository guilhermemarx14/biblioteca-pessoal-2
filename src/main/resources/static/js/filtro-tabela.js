// Barras de busca: um <input data-filtro-tabela="id-da-tabela"> filtra as linhas (tr[data-linha]) daquela tabela
// enquanto o usuário digita. Ignora maiúsculas e acentos, e exige que todas as palavras digitadas apareçam na linha.
(function () {
    const normalizar = texto => texto.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();

    // Texto pesquisável de uma linha: tudo, menos os botões da coluna de ações
    const textoDaLinha = linha => normalizar(Array.from(linha.cells)
        .filter(celula => !celula.classList.contains('coluna-acoes'))
        .map(celula => celula.textContent)
        .join(' '));

    document.querySelectorAll('input[data-filtro-tabela]').forEach(campo => {
        const id = campo.dataset.filtroTabela;
        const tabela = document.getElementById(id);
        if (!tabela) {
            return;
        }
        const linhas = Array.from(tabela.querySelectorAll('tbody tr[data-linha]'));
        const textos = linhas.map(textoDaLinha);
        const semResultados = tabela.querySelector('tr.sem-resultados');
        const contador = document.querySelector('[data-contador="' + id + '"]');

        function filtrar() {
            const termos = normalizar(campo.value).split(/\s+/).filter(Boolean);
            let visiveis = 0;
            linhas.forEach((linha, i) => {
                const mostrar = termos.every(termo => textos[i].includes(termo));
                linha.hidden = !mostrar;
                if (mostrar) {
                    visiveis++;
                }
            });
            if (semResultados) {
                semResultados.hidden = visiveis > 0 || linhas.length === 0;
            }
            if (contador) {
                contador.textContent = termos.length === 0 ? '' : visiveis + ' de ' + linhas.length;
            }
        }

        campo.addEventListener('input', filtrar);
        // O navegador pode restaurar o texto digitado ao voltar para a página
        filtrar();
    });
})();
