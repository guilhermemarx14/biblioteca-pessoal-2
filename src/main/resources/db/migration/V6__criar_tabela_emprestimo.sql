CREATE TABLE emprestimo (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    id_livro INTEGER NOT NULL,
    nome_pessoa TEXT NOT NULL,
    data_emprestimo TEXT NOT NULL,
    FOREIGN KEY (id_livro) REFERENCES livro (id)
);

CREATE INDEX idx_emprestimo_id_livro ON emprestimo (id_livro);
