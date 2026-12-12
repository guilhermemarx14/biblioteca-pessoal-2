// Formulários com o atributo data-carregando mostram o modal #carregando ao serem enviados
(function () {
    const modal = document.getElementById('carregando');
    if (!modal) {
        return;
    }
    const botoes = () => document.querySelectorAll('form[data-carregando] button[type=submit]');

    document.querySelectorAll('form[data-carregando]').forEach(form => {
        form.addEventListener('submit', () => {
            modal.hidden = false;
            form.querySelectorAll('button[type=submit]').forEach(botao => { botao.disabled = true; });
        });
    });

    // Ao voltar pelo histórico o navegador pode restaurar a página com o modal aberto
    window.addEventListener('pageshow', () => {
        modal.hidden = true;
        botoes().forEach(botao => { botao.disabled = false; });
    });
})();
