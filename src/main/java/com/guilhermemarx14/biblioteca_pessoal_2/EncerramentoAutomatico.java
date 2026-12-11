package com.guilhermemarx14.biblioteca_pessoal_2;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.ResponseEntity;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * Encerra a aplicação quando o navegador é fechado. Cada página mantém uma conexão SSE aberta em /eventos;
 * quando não resta nenhuma por mais do que a tolerância, a aplicação é finalizada.
 * A tolerância evita o encerramento ao navegar entre páginas ou atualizar (a conexão cai e reabre em seguida).
 */
@RestController
public class EncerramentoAutomatico {

	private static final Logger log = LoggerFactory.getLogger(EncerramentoAutomatico.class);

	private final Set<SseEmitter> conexoes = ConcurrentHashMap.newKeySet();
	private final ConfigurableApplicationContext contexto;
	private final boolean ativo;
	private final Duration tolerancia;

	private ScheduledExecutorService agendador;
	// Só encerra depois que algum navegador se conectou, para não desligar um app que nunca foi aberto
	private volatile boolean houveConexao;
	private Instant semConexaoDesde;

	public EncerramentoAutomatico(ConfigurableApplicationContext contexto,
			@Value("${app.encerrar-ao-fechar:false}") boolean habilitado,
			@Value("${app.encerrar-tolerancia-segundos:5}") long toleranciaSegundos) {
		this.contexto = contexto;
		// Em desenvolvimento (devtools presente) o app reinicia com frequência, então não se encerra sozinho
		this.ativo = habilitado
				&& !ClassUtils.isPresent("org.springframework.boot.devtools.restart.Restarter", getClass().getClassLoader());
		this.tolerancia = Duration.ofSeconds(toleranciaSegundos);
	}

	@PostConstruct
	void iniciar() {
		if (!ativo) {
			return;
		}
		agendador = Executors.newSingleThreadScheduledExecutor(r -> {
			Thread thread = new Thread(r, "encerramento-automatico");
			thread.setDaemon(true);
			return thread;
		});
		agendador.scheduleWithFixedDelay(this::verificar, 1, 1, TimeUnit.SECONDS);
	}

	@PreDestroy
	void parar() {
		if (agendador != null) {
			agendador.shutdownNow();
		}
	}

	@GetMapping("/eventos")
	public ResponseEntity<SseEmitter> eventos() {
		if (!ativo) {
			// 204 faz o EventSource do navegador desistir de reconectar
			return ResponseEntity.noContent().build();
		}
		SseEmitter emitter = new SseEmitter(0L);
		emitter.onCompletion(() -> conexoes.remove(emitter));
		emitter.onTimeout(() -> conexoes.remove(emitter));
		emitter.onError(erro -> conexoes.remove(emitter));
		conexoes.add(emitter);
		houveConexao = true;
		return ResponseEntity.ok(emitter);
	}

	private void verificar() {
		try {
			// O servidor só percebe que o navegador saiu ao tentar escrever na conexão
			for (SseEmitter emitter : conexoes) {
				try {
					emitter.send(SseEmitter.event().comment("ping"));
				} catch (IOException | IllegalStateException e) {
					conexoes.remove(emitter);
				}
			}

			if (!conexoes.isEmpty() || !houveConexao) {
				semConexaoDesde = null;
				return;
			}
			if (semConexaoDesde == null) {
				semConexaoDesde = Instant.now();
			} else if (Duration.between(semConexaoDesde, Instant.now()).compareTo(tolerancia) >= 0) {
				encerrar();
			}
		} catch (RuntimeException e) {
			log.warn("Falha ao verificar conexões do navegador", e);
		}
	}

	private void encerrar() {
		log.info("Nenhum navegador conectado; encerrando a aplicação");
		houveConexao = false;
		// Em outra thread, pois o @PreDestroy interrompe o agendador que executa este código
		Thread thread = new Thread(() -> System.exit(SpringApplication.exit(contexto, () -> 0)), "encerrar-aplicacao");
		thread.start();
	}
}
