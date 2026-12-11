package com.guilhermemarx14.biblioteca_pessoal_2.model;

import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "autor")
@Getter
@Setter
@NoArgsConstructor
public class Autor {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String nomeAutor;

	// Lado inverso (somente leitura); o relacionamento é mantido por Livro.autores
	@ManyToMany(mappedBy = "autores")
	private Set<Livro> livros = new LinkedHashSet<>();

	public Autor(String nomeAutor) {
		this.nomeAutor = nomeAutor;
	}
}
