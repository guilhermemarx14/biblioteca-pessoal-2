-- Capas do Internet Archive gravadas antes da validação podem ser o ícone genérico de "sem capa";
-- apagadas, são buscadas de novo (e validadas) ao abrir o livro
UPDATE livro SET imagem = NULL WHERE imagem LIKE 'https://archive.org/services/img/%';
