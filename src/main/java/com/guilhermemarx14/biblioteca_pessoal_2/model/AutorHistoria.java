package com.guilhermemarx14.biblioteca_pessoal_2.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// Uma história por autor: a chave é o próprio id do autor
@Entity
@Table(name = "autor_historia")
@Getter
@Setter
@NoArgsConstructor
public class AutorHistoria {

	@Id
	private Long idAutor;

	@Column(length = 1000)
	private String historia;

	public AutorHistoria(Long idAutor, String historia) {
		this.idAutor = idAutor;
		this.historia = historia;
	}
}
