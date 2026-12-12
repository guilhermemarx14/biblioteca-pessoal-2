ALTER TABLE livro ADD COLUMN imagem TEXT;

ALTER TABLE livro ADD COLUMN sumario VARCHAR(500) CHECK (sumario IS NULL OR length(sumario) <= 500);
