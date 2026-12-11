CREATE TABLE autor (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    id_livro INTEGER NOT NULL,
    nome_autor TEXT NOT NULL,
    FOREIGN KEY (id_livro) REFERENCES livro (id)
);

CREATE INDEX idx_autor_id_livro ON autor (id_livro);
