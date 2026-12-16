package com.tournees.tournees.web;

import java.time.LocalDate;
import com.tournees.tournees.TableauDeBord;
import com.tournees.tournees.TableauDeBordService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class TableauDeBordController {

    private final TableauDeBordService tableauDeBord;

    TableauDeBordController(TableauDeBordService tableauDeBord) {
        this.tableauDeBord = tableauDeBord;
    }

    /** Indicateurs de livraison du ... au ... inclus (92 jours au plus). */
    @GetMapping("/tableau-de-bord")
    @PreAuthorize("hasRole('GERANT')")
    TableauDeBord calculer(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return tableauDeBord.calculer(du, au);
    }
}
