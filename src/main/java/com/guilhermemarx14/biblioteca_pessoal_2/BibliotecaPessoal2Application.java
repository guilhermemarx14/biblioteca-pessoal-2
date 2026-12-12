package com.guilhermemarx14.biblioteca_pessoal_2;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BibliotecaPessoal2Application {

	public static void main(String[] args) {
		// Redes corporativas com inspeção de TLS usam certificados instalados no Windows, ausentes no cacerts do JDK
		if (System.getProperty("os.name", "").toLowerCase().contains("win")
				&& System.getProperty("javax.net.ssl.trustStoreType") == null
				&& System.getProperty("javax.net.ssl.trustStore") == null) {
			System.setProperty("javax.net.ssl.trustStoreType", "WINDOWS-ROOT");
		}
		SpringApplication.run(BibliotecaPessoal2Application.class, args);
	}

}
