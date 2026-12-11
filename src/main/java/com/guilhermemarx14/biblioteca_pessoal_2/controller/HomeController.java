package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

	@GetMapping("/")
	public String index(Model model) {
		model.addAttribute("titulo", "Biblioteca Pessoal");
		return "index";
	}
}
