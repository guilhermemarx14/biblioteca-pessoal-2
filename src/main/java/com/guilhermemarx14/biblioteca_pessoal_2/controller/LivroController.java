package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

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
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterComplementosLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterComplementosLivroUseCase.Complementos;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterSumarioLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.PreencherHistoriaAutoresUseCase;

@Controller
@RequestMapping("/livros")
public class LivroController {

	private final LivroService livroService;
	private final ObterSumarioLivroUseCase obterSumarioLivro;
	private final ObterCapaLivroUseCase obterCapaLivro;
	private final ObterComplementosLivroUseCase obterComplementos;
	private final PreencherHistoriaAutoresUseCase preencherHistoriaAutores;

	public LivroController(LivroService livroService, ObterSumarioLivroUseCase obterSumarioLivro,
			ObterCapaLivroUseCase obterCapaLivro, ObterComplementosLivroUseCase obterComplementos,
			PreencherHistoriaAutoresUseCase preencherHistoriaAutores) {
		this.livroService = livroService;
		this.obterSumarioLivro = obterSumarioLivro;
		this.obterCapaLivro = obterCapaLivro;
		this.obterComplementos = obterComplementos;
		this.preencherHistoriaAutores = preencherHistoriaAutores;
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
		Livro dados = form.paraLivro();
		try {
			livroService.validarCadastro(dados);
			// Busca imagem, sumário e história dos autores ANTES de gravar; o livro só é salvo com tudo pronto
			Complementos complementos = obterComplementos.executar(livroService.rascunho(null, dados, form.nomesAutores()));
			dados.setImagem(complementos.imagem());
			dados.setSumario(complementos.sumario());
			Livro livro = livroService.cadastrar(dados, form.nomesAutores(), form.nomesClassificacoes());
			preencherHistoriaAutores.gravar(livro.getAutores(), complementos.historias());
			avisarSeNecessario(redirect, complementos.falhas());
		} catch (IllegalArgumentException e) {
			model.addAttribute("erro", e.getMessage());
			return formulario(model, form, "Novo livro", "/livros");
		}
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
		Livro dados = form.paraLivro();
		try {
			livroService.validarAtualizacao(id, dados);
			// Busca imagem, sumário e história dos autores ANTES de gravar. O que já está gravado e continua valendo
			// (mesmo título, ISBN e autores) não é buscado de novo
			Complementos complementos = obterComplementos
					.executar(livroService.rascunho(id, dados, form.nomesAutores()));
			dados.setImagem(complementos.imagem());
			dados.setSumario(complementos.sumario());
			Livro livro = livroService.atualizar(id, dados, form.nomesAutores(), form.nomesClassificacoes());
			preencherHistoriaAutores.gravar(livro.getAutores(), complementos.historias());
			avisarSeNecessario(redirect, complementos.falhas());
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
			return "redirect:/livros";
		} catch (IllegalArgumentException e) {
			model.addAttribute("erro", e.getMessage());
			return formulario(model, form, "Editar livro", "/livros/" + id);
		}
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

	// O livro é gravado mesmo que alguma busca falhe (ex.: cota do Gemini esgotada); a falha vira um aviso
	private void avisarSeNecessario(RedirectAttributes redirect, List<String> falhas) {
		if (!falhas.isEmpty()) {
			redirect.addFlashAttribute("aviso", "Livro salvo, mas não foi possível obter " + String.join(" e ", falhas)
					+ ". Serão buscados novamente ao abrir ou salvar o livro.");
		}
	}
	private String formulario(Model model, LivroForm form, String titulo, String acao) {
		model.addAttribute("form", form);
		model.addAttribute("tituloPagina", titulo);
		model.addAttribute("acao", acao);
		return "livros/form";
	}
}
