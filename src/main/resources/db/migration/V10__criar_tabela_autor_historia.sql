CREATE TABLE autor_historia (
    id_autor INTEGER PRIMARY KEY,
    historia VARCHAR(1000) CHECK (historia IS NULL OR length(historia) <= 1000),
    FOREIGN KEY (id_autor) REFERENCES autor (id)
);
