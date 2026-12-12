package com.guilhermemarx14.biblioteca_pessoal_2;

import org.springframework.stereotype.Component;

/** Dá acesso, nos templates, aos formatadores de {@link Utils}: {@code ${@formato.capitalizar(texto)}}. */
@Component("formato")
public class FormatoTexto {

	public String capitalizar(String texto) {
		return Utils.capitalizarPalavras(texto);
	}
}
