package com.guilhermemarx14.biblioteca_pessoal_2.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Classificacao;

public interface ClassificacaoRepository extends JpaRepository<Classificacao, Long> {

	List<Classificacao> findAllByOrderByClassificacaoAsc();

	// A coluna classificacao usa COLLATE NOCASE, então a busca ignora maiúsculas/minúsculas
	Optional<Classificacao> findByClassificacao(String classificacao);
}
