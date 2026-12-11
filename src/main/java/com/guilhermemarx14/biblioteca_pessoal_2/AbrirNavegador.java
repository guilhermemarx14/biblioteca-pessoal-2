package com.guilhermemarx14.biblioteca_pessoal_2;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// Abre o navegador na página inicial quando a aplicação termina de subir
@Component
@ConditionalOnProperty(name = "app.abrir-navegador", havingValue = "true")
public class AbrirNavegador {

	private static final Logger log = LoggerFactory.getLogger(AbrirNavegador.class);
	// Propriedade de sistema sobrevive aos reinícios do devtools, evitando abrir o navegador a cada restart
	private static final String JA_ABERTO = "app.navegador.aberto";

	private final int porta;

	public AbrirNavegador(@Value("${server.port:8080}") int porta) {
		this.porta = porta;
	}

	@EventListener(ApplicationReadyEvent.class)
	public void abrir() {
		if (System.getProperty(JA_ABERTO) != null) {
			return;
		}
		System.setProperty(JA_ABERTO, "true");

		String url = "http://localhost:" + porta + "/";
		String os = System.getProperty("os.name").toLowerCase();
		try {
			if (os.contains("win")) {
				new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
			} else if (os.contains("mac")) {
				new ProcessBuilder("open", url).start();
			} else {
				new ProcessBuilder("xdg-open", url).start();
			}
		} catch (IOException e) {
			log.warn("Não foi possível abrir o navegador. Acesse {}", url, e);
		}
	}
}
