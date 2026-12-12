package com.guilhermemarx14.biblioteca_pessoal_2.model;

import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "livro")
@Getter
@Setter
@NoArgsConstructor
public class Livro {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String isbn;

	private String titulo;

	private boolean lido;

	private int quantidade = 1;

	// URL da capa, obtida em segundo plano pelo servidor MCP Books
	private String imagem;

	@Column(length = 500)
	private String sumario;

	@ManyToMany
	@JoinTable(name = "livro_autor",
			joinColumns = @JoinColumn(name = "id_livro"),
			inverseJoinColumns = @JoinColumn(name = "id_autor"))
	private Set<Autor> autores = new LinkedHashSet<>();

	@ManyToMany
	@JoinTable(name = "livro_classificacao",
			joinColumns = @JoinColumn(name = "id_livro"),
			inverseJoinColumns = @JoinColumn(name = "id_classificacao"))
	private Set<Classificacao> classificacoes = new LinkedHashSet<>();
}
