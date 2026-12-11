package com.guilhermemarx14.biblioteca_pessoal_2.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;

public interface AutorRepository extends JpaRepository<Autor, Long> {

	// A coluna nome_autor usa COLLATE NOCASE, então a busca ignora maiúsculas/minúsculas
	Optional<Autor> findByNomeAutor(String nomeAutor);
}
