package com.guilhermemarx14.biblioteca_pessoal_2.form;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Classificacao;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LivroForm {

	private String isbn;
	private String titulo;
	private boolean lido;
	private int quantidade = 1;
	// Nomes separados por vírgula
	private String autores = "";
	private String classificacoes = "";

	public static LivroForm de(Livro livro) {
		LivroForm form = new LivroForm();
		form.isbn = livro.getIsbn();
		form.titulo = livro.getTitulo();
		form.lido = livro.isLido();
		form.quantidade = livro.getQuantidade();
		form.autores = livro.getAutores().stream().map(Autor::getNomeAutor).collect(Collectors.joining(", "));
		form.classificacoes = livro.getClassificacoes().stream().map(Classificacao::getClassificacao)
				.collect(Collectors.joining(", "));
		return form;
	}

	public Livro paraLivro() {
		Livro livro = new Livro();
		livro.setIsbn(isbn);
		livro.setTitulo(titulo);
		livro.setLido(lido);
		livro.setQuantidade(quantidade);
		return livro;
	}

	public List<String> nomesAutores() {
		return separar(autores);
	}

	public List<String> nomesClassificacoes() {
		return separar(classificacoes);
	}

	private static List<String> separar(String texto) {
		return texto == null ? List.of() : Arrays.asList(texto.split(","));
	}
}
