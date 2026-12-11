package com.guilhermemarx14.biblioteca_pessoal_2.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;

public interface LivroRepository extends JpaRepository<Livro, Long> {

	Optional<Livro> findByIsbn(String isbn);

	List<Livro> findAllByOrderByTituloAsc();

	List<Livro> findByClassificacoesId(Long idClassificacao);

	boolean existsByAutoresId(Long idAutor);

	boolean existsByClassificacoesId(Long idClassificacao);
}
