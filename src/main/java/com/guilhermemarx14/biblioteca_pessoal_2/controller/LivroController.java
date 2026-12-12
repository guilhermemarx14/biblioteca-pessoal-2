package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.guilhermemarx14.biblioteca_pessoal_2.form.LivroForm;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterCapaLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterSumarioLivroUseCase;

@Controller
@RequestMapping("/livros")
public class LivroController {

	private static final long TEMPO_MAXIMO_BUSCA_SEGUNDOS = 120;

	private final LivroService livroService;
	private final ObterSumarioLivroUseCase obterSumarioLivro;
	private final ObterCapaLivroUseCase obterCapaLivro;

	public LivroController(LivroService livroService, ObterSumarioLivroUseCase obterSumarioLivro,
			ObterCapaLivroUseCase obterCapaLivro) {
		this.livroService = livroService;
		this.obterSumarioLivro = obterSumarioLivro;
		this.obterCapaLivro = obterCapaLivro;
	}

	@GetMapping
	public String listar(Model model) {
		model.addAttribute("livros", livroService.listar());
		return "livros/lista";
	}

	@GetMapping("/{id}")
	public String detalhar(@PathVariable Long id, Model model, RedirectAttributes redirect) {
		try {
			model.addAttribute("livro", livroService.buscar(id));
			return "livros/detalhe";
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
			return "redirect:/livros";
		}
	}

	// O sumário é gerado em segundo plano (a chamada ao Gemini é lenta); a página consulta até ficar pronto
	@GetMapping(value = "/{id}/sumario", produces = "text/plain;charset=UTF-8")
	@ResponseBody
	public ResponseEntity<String> sumario(@PathVariable Long id) {
		try {
			CompletableFuture<String> futuro = obterSumarioLivro.executarEmSegundoPlano(livroService.buscar(id));
			if (!futuro.isDone()) {
				return ResponseEntity.accepted().body("Gerando sumário...");
			}
			return ResponseEntity.ok(futuro.join());
		} catch (NoSuchElementException e) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
		} catch (CompletionException e) {
			return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(e.getCause().getMessage());
		} catch (IllegalStateException e) {
			return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(e.getMessage());
		}
	}

	// A capa é buscada em segundo plano (subir o servidor MCP é lento); a página consulta até ficar pronta
	@GetMapping(value = "/{id}/capa", produces = "text/plain;charset=UTF-8")
	@ResponseBody
	public ResponseEntity<String> capa(@PathVariable Long id) {
		try {
			CompletableFuture<Optional<String>> futuro = obterCapaLivro.executarEmSegundoPlano(livroService.buscar(id));
			if (!futuro.isDone()) {
				return ResponseEntity.accepted().build();
			}
			return futuro.join().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
		} catch (NoSuchElementException e) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
		} catch (CompletionException e) {
			return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(e.getCause().getMessage());
		} catch (IllegalArgumentException | IllegalStateException e) {
			return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(e.getMessage());
		}
	}

	@GetMapping("/novo")
	public String novo(Model model) {
		return formulario(model, new LivroForm(), "Novo livro", "/livros");
	}

	@PostMapping
	public String cadastrar(@ModelAttribute("form") LivroForm form, Model model, RedirectAttributes redirect) {
		Livro livro;
		try {
			livro = livroService.cadastrar(form.paraLivro(), form.nomesAutores(), form.nomesClassificacoes());
		} catch (IllegalArgumentException e) {
			model.addAttribute("erro", e.getMessage());
			return formulario(model, form, "Novo livro", "/livros");
		}
		avisarSeNecessario(redirect, buscarImagemESumario(livro));
		redirect.addFlashAttribute("sucesso", "Livro cadastrado");
		return "redirect:/livros";
	}

	@GetMapping("/{id}/editar")
	public String editar(@PathVariable Long id, Model model, RedirectAttributes redirect) {
		try {
			return formulario(model, LivroForm.de(livroService.buscar(id)), "Editar livro", "/livros/" + id);
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
			return "redirect:/livros";
		}
	}

	@PostMapping("/{id}")
	public String atualizar(@PathVariable Long id, @ModelAttribute("form") LivroForm form, Model model,
			RedirectAttributes redirect) {
		Livro livro;
		try {
			livro = livroService.atualizar(id, form.paraLivro(), form.nomesAutores(), form.nomesClassificacoes());
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
			return "redirect:/livros";
		} catch (IllegalArgumentException e) {
			model.addAttribute("erro", e.getMessage());
			return formulario(model, form, "Editar livro", "/livros/" + id);
		}
		avisarSeNecessario(redirect, buscarImagemESumario(livro));
		redirect.addFlashAttribute("sucesso", "Livro atualizado");
		return "redirect:/livros";
	}

	@PostMapping("/{id}/excluir")
	public String excluir(@PathVariable Long id, RedirectAttributes redirect) {
		try {
			livroService.excluir(id);
			redirect.addFlashAttribute("sucesso", "Livro excluído");
		} catch (NoSuchElementException | IllegalStateException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
		}
		return "redirect:/livros";
	}

	private void avisarSeNecessario(RedirectAttributes redirect, String aviso) {
		if (aviso != null) {
			redirect.addFlashAttribute("aviso", aviso);
		}
	}

	// Imagem (servidor MCP) e sumário (Gemini) são buscados em paralelo, mas a resposta só sai quando ambos terminam.
	// O livro já está salvo: uma falha vira aviso, não desfaz o cadastro. O que já estiver gravado não é buscado de
	// novo. Os resultados são gravados aqui, na thread da requisição: ela mantém a única conexão do banco enquanto
	// espera, então gravar de outra thread travaria até o tempo da conexão esgotar. Devolve o aviso, ou null se tudo
	// deu certo.
	private String buscarImagemESumario(Livro livro) {
		CompletableFuture<Optional<String>> imagem = iniciar(() -> obterCapaLivro.buscarEmSegundoPlano(livro));
		CompletableFuture<String> sumario = iniciar(() -> obterSumarioLivro.buscarEmSegundoPlano(livro));

		List<String> falhas = new ArrayList<>();
		String falhaImagem = tentar(() -> {
			Optional<String> url = esperar(imagem);
			if (url.isPresent() && !url.get().equals(livro.getImagem())) {
				livroService.salvarImagem(livro.getId(), url.get());
			}
		});
		if (falhaImagem != null) {
			falhas.add("a imagem (" + falhaImagem + ")");
		}
		String falhaSumario = tentar(() -> {
			String texto = esperar(sumario);
			if (!texto.equals(livro.getSumario())) {
				livroService.salvarSumario(livro.getId(), texto);
			}
		});
		if (falhaSumario != null) {
			falhas.add("o sumário (" + falhaSumario + ")");
		}
		return falhas.isEmpty() ? null
				: "Livro salvo, mas não foi possível obter " + String.join(" e ", falhas)
						+ ". Eles serão buscados novamente ao abrir o livro.";
	}

	private <T> CompletableFuture<T> iniciar(Supplier<CompletableFuture<T>> busca) {
		try {
			return busca.get();
		} catch (RuntimeException e) {
			return CompletableFuture.failedFuture(e);
		}
	}

	private <T> T esperar(CompletableFuture<T> busca) throws Exception {
		return busca.get(TEMPO_MAXIMO_BUSCA_SEGUNDOS, TimeUnit.SECONDS);
	}

	@FunctionalInterface
	private interface Etapa {
		void executar() throws Exception;
	}

	// Devolve null se a etapa deu certo; senão, o motivo da falha em uma linha curta
	private String tentar(Etapa etapa) {
		try {
			etapa.executar();
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return "interrompida";
		} catch (TimeoutException e) {
			return "tempo esgotado";
		} catch (Exception e) {
			Throwable causa = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
			String motivo = causa.getMessage() == null ? causa.getClass().getSimpleName()
					: causa.getMessage().replaceAll("\\s+", " ").strip();
			return motivo.length() > 200 ? motivo.substring(0, 200) + "…" : motivo;
		}
	}

	private String formulario(Model model, LivroForm form, String titulo, String acao) {
		model.addAttribute("form", form);
		model.addAttribute("tituloPagina", titulo);
		model.addAttribute("acao", acao);
		return "livros/form";
	}
}
