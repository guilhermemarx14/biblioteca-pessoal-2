-- Classificação com nome único (sem diferenciar maiúsculas/minúsculas), mantendo os vínculos existentes com livros
CREATE TABLE classificacao_nova (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    classificacao TEXT NOT NULL COLLATE NOCASE UNIQUE
);

INSERT INTO classificacao_nova (id, classificacao)
SELECT MIN(id), classificacao FROM classificacao GROUP BY classificacao COLLATE NOCASE;

CREATE TABLE livro_classificacao_nova (
    id_livro INTEGER NOT NULL,
    id_classificacao INTEGER NOT NULL,
    PRIMARY KEY (id_livro, id_classificacao),
    FOREIGN KEY (id_livro) REFERENCES livro (id),
    FOREIGN KEY (id_classificacao) REFERENCES classificacao_nova (id)
);

INSERT INTO livro_classificacao_nova (id_livro, id_classificacao)
SELECT DISTINCT lc.id_livro, n.id
FROM livro_classificacao lc
JOIN classificacao c ON c.id = lc.id_classificacao
JOIN classificacao_nova n ON n.classificacao = c.classificacao COLLATE NOCASE;

DROP TABLE livro_classificacao;
DROP TABLE classificacao;

ALTER TABLE classificacao_nova RENAME TO classificacao;
ALTER TABLE livro_classificacao_nova RENAME TO livro_classificacao;

CREATE INDEX idx_livro_classificacao_id_classificacao ON livro_classificacao (id_classificacao);
