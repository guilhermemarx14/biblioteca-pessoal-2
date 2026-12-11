package com.guilhermemarx14.biblioteca_pessoal_2.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Emprestimo;

public interface EmprestimoRepository extends JpaRepository<Emprestimo, Long> {

	List<Emprestimo> findAllByOrderByDataEmprestimoDesc();

	List<Emprestimo> findByLivroIdOrderByDataEmprestimoDesc(Long idLivro);
}
