package com.ferreteriavm.api.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaFallbackController {

    @GetMapping({
        "/",
        "/login",
        "/catalogo",
        "/pos",
        "/cobrar",
        "/inventario",
        "/importar",
        "/compras"
    })
    public String forwardToSpaShell() {
        return "forward:/index.html";
    }
}
