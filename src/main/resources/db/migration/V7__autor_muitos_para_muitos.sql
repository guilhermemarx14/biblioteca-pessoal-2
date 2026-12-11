-- Autor passa a ser independente do livro (N:N via livro_autor); nomes únicos sem diferenciar maiúsculas/minúsculas
CREATE TABLE autor_novo (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nome_autor TEXT NOT NULL COLLATE NOCASE UNIQUE
);

INSERT INTO autor_novo (id, nome_autor)
SELECT MIN(id), nome_autor FROM autor GROUP BY nome_autor COLLATE NOCASE;

CREATE TABLE livro_autor (
    id_livro INTEGER NOT NULL,
    id_autor INTEGER NOT NULL,
    PRIMARY KEY (id_livro, id_autor),
    FOREIGN KEY (id_livro) REFERENCES livro (id),
    FOREIGN KEY (id_autor) REFERENCES autor_novo (id)
);

INSERT INTO livro_autor (id_livro, id_autor)
SELECT DISTINCT a.id_livro, n.id
FROM autor a
JOIN autor_novo n ON n.nome_autor = a.nome_autor COLLATE NOCASE;

CREATE INDEX idx_livro_autor_id_autor ON livro_autor (id_autor);

DROP TABLE autor;

ALTER TABLE autor_novo RENAME TO autor;
