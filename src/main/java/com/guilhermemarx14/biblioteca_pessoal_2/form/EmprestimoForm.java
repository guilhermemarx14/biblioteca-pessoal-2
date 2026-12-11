package com.guilhermemarx14.biblioteca_pessoal_2.form;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Emprestimo;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EmprestimoForm {

	private Long idLivro;
	private String nomePessoa;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate dataEmprestimo = LocalDate.now();

	public static EmprestimoForm de(Emprestimo emprestimo) {
		EmprestimoForm form = new EmprestimoForm();
		form.idLivro = emprestimo.getLivro().getId();
		form.nomePessoa = emprestimo.getNomePessoa();
		form.dataEmprestimo = emprestimo.getDataEmprestimo();
		return form;
	}
}
