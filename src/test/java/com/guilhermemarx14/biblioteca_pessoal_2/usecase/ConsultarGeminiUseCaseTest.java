package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ConsultarGeminiUseCaseTest {

	private static final String URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-test:generateContent";

	private MockRestServiceServer servidor;
	private ConsultarGeminiUseCase useCase;
	private AnnotationConfigApplicationContext contexto;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		servidor = MockRestServiceServer.bindTo(builder).build();

		contexto = new AnnotationConfigApplicationContext();
		contexto.getEnvironment().getPropertySources().addFirst(new MapPropertySource("gemini-test",
				Map.of("gemini.api-key", "chave-teste", "gemini.model", "gemini-test")));
		contexto.getBeanFactory().registerSingleton("restClientBuilder", builder);
		contexto.register(ConsultarGeminiUseCase.class);
		contexto.refresh();
		useCase = contexto.getBean(ConsultarGeminiUseCase.class);
	}

	@AfterEach
	void tearDown() {
		contexto.close();
	}

	@Test
	void retornaTextoDaRespostaEEnviaPerguntaEChave() {
		servidor.expect(requestTo(URL))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header("x-goog-api-key", "chave-teste"))
				.andExpect(content().json("{\"contents\":[{\"parts\":[{\"text\":\"Quem escreveu Dom Casmurro?\"}]}]}"))
				.andRespond(withSuccess(
						"{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Machado \"},{\"text\":\"de Assis\"}]}}]}",
						MediaType.APPLICATION_JSON));

		String resposta = useCase.executar("  Quem escreveu Dom Casmurro?  ");

		assertThat(resposta).isEqualTo("Machado de Assis");
		servidor.verify();
	}

	@Test
	void enviaNivelDeRaciocinioQuandoConfigurado() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer mock = MockRestServiceServer.bindTo(builder).build();
		ConsultarGeminiUseCase rapido = new ConsultarGeminiUseCase(builder, "chave-teste", "gemini-test", " LOW ");
		mock.expect(requestTo(URL))
				.andExpect(content().json("{\"generationConfig\":{\"thinkingConfig\":{\"thinkingLevel\":\"low\"}}}"))
				.andRespond(withSuccess("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}",
						MediaType.APPLICATION_JSON));

		assertThat(rapido.executar("oi")).isEqualTo("ok");
		mock.verify();
	}

	@Test
	void tentaDeNovoQuandoGeminiEstaComDemandaAlta() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer mock = MockRestServiceServer.bindTo(builder).build();
		ConsultarGeminiUseCase comRetentativa = new ConsultarGeminiUseCase(builder, "chave-teste", "gemini-test", "", 0);
		mock.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
		mock.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
		mock.expect(requestTo(URL)).andRespond(withSuccess(
				"{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}", MediaType.APPLICATION_JSON));

		assertThat(comRetentativa.executar("oi")).isEqualTo("ok");
		mock.verify();
	}

	@Test
	void trocaParaOModeloDeReservaQuandoACotaDoPrincipalAcaba() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer mock = MockRestServiceServer.bindTo(builder).build();
		ConsultarGeminiUseCase comReserva = new ConsultarGeminiUseCase(builder, "chave-teste", "gemini-test", "", 0,
				"modelo-reserva");
		mock.expect(ExpectedCount.once(), requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		mock.expect(ExpectedCount.once(), requestTo(
				"https://generativelanguage.googleapis.com/v1beta/models/modelo-reserva:generateContent"))
				.andRespond(withSuccess("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}",
						MediaType.APPLICATION_JSON));

		assertThat(comReserva.executar("oi")).isEqualTo("ok");
		mock.verify();
	}

	@Test
	void modeloEscolhidoSemCotaTentaOPrincipalDepoisAReserva() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer mock = MockRestServiceServer.bindTo(builder).build();
		ConsultarGeminiUseCase comReserva = new ConsultarGeminiUseCase(builder, "chave-teste", "gemini-test", "", 0,
				"modelo-reserva");
		String base = "https://generativelanguage.googleapis.com/v1beta/models/";
		mock.expect(ExpectedCount.once(), requestTo(base + "modelo-leve:generateContent"))
				.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		mock.expect(ExpectedCount.once(), requestTo(base + "gemini-test:generateContent"))
				.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		mock.expect(ExpectedCount.once(), requestTo(base + "modelo-reserva:generateContent"))
				.andRespond(withSuccess("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}",
						MediaType.APPLICATION_JSON));

		assertThat(comReserva.executar("oi", "modelo-leve")).isEqualTo("ok");
		mock.verify();
	}

	@Test
	void naoTrocaDeModeloQuandoAFalhaNaoEDeCota() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer mock = MockRestServiceServer.bindTo(builder).build();
		ConsultarGeminiUseCase comReserva = new ConsultarGeminiUseCase(builder, "chave-teste", "gemini-test", "", 0,
				"modelo-reserva");
		mock.expect(ExpectedCount.once(), requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

		assertThatThrownBy(() -> comReserva.executar("oi")).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Falha ao consultar o Gemini");
		mock.verify();
	}

	@Test
	void informaTodosOsModelosTentadosQuandoNenhumTemCota() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer mock = MockRestServiceServer.bindTo(builder).build();
		ConsultarGeminiUseCase comReserva = new ConsultarGeminiUseCase(builder, "chave-teste", "gemini-test", "", 0,
				"modelo-reserva");
		mock.expect(ExpectedCount.times(2), requestTo(org.hamcrest.Matchers.startsWith(
				"https://generativelanguage.googleapis.com/v1beta/models/")))
				.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThatThrownBy(() -> comReserva.executar("oi")).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Cota de uso do Gemini esgotada para os modelos gemini-test e modelo-reserva");
		mock.verify();
	}

	@Test
	void naoRepeteQuandoACotaEstaEsgotada() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer mock = MockRestServiceServer.bindTo(builder).build();
		ConsultarGeminiUseCase comRetentativa = new ConsultarGeminiUseCase(builder, "chave-teste", "gemini-test", "", 0);
		mock.expect(ExpectedCount.once(), requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThatThrownBy(() -> comRetentativa.executar("oi")).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Cota de uso do Gemini esgotada para o modelo gemini-test");
		mock.verify();
	}

	@Test
	void usaOModeloInformadoNaChamada() {
		servidor.expect(requestTo(
				"https://generativelanguage.googleapis.com/v1beta/models/outro-modelo:generateContent"))
				.andRespond(withSuccess("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}",
						MediaType.APPLICATION_JSON));

		assertThat(useCase.executar("oi", "outro-modelo")).isEqualTo("ok");
		servidor.verify();
	}

	@Test
	void desistePoisTresTentativasComDemandaAlta() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer mock = MockRestServiceServer.bindTo(builder).build();
		ConsultarGeminiUseCase comRetentativa = new ConsultarGeminiUseCase(builder, "chave-teste", "gemini-test", "", 0);
		mock.expect(ExpectedCount.times(3), requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

		assertThatThrownBy(() -> comRetentativa.executar("oi")).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Falha ao consultar o Gemini");
		mock.verify();
	}

	@Test
	void lancaErroQuandoPerguntaVazia() {
		assertThatThrownBy(() -> useCase.executar("  ")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> useCase.executar(null)).isInstanceOf(IllegalArgumentException.class);
		servidor.verify();
	}

	@Test
	void lancaErroQuandoChaveNaoConfigurada() {
		ConsultarGeminiUseCase semChave = new ConsultarGeminiUseCase(RestClient.builder(), "", "gemini-test");

		assertThatThrownBy(() -> semChave.executar("oi")).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("gemini.api-key");
	}

	@Test
	void lancaErroQuandoRespostaSemTexto() {
		servidor.expect(requestTo(URL)).andRespond(withSuccess("{\"candidates\":[]}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> useCase.executar("oi")).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("não retornou");
	}

	@Test
	void lancaErroQuandoApiFalha() {
		servidor.expect(requestTo(URL)).andRespond(withServerError());

		assertThatThrownBy(() -> useCase.executar("oi")).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Falha ao consultar o Gemini");
	}
}
