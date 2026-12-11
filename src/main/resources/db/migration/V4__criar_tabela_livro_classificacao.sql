CREATE TABLE livro_classificacao (
    id_livro INTEGER NOT NULL,
    id_classificacao INTEGER NOT NULL,
    PRIMARY KEY (id_livro, id_classificacao),
    FOREIGN KEY (id_livro) REFERENCES livro (id),
    FOREIGN KEY (id_classificacao) REFERENCES classificacao (id)
);

CREATE INDEX idx_livro_classificacao_id_classificacao ON livro_classificacao (id_classificacao);
