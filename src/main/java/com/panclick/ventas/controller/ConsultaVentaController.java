package com.panclick.ventas.controller;

import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.ventas.dto.DatosVenta;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.TipoVenta;
import com.panclick.ventas.service.ConsultaVentaService;

// Expone las consultas de ventas y sus detalles
// históricos mediante la API REST de Panclick.
@RestController
@RequestMapping("/api/ventas")
public class ConsultaVentaController {

    // DEPENDENCIAS

    private final ConsultaVentaService ventas;

    // CONSTRUCTOR

    // Inyecta el servicio encargado de recuperar
    // las ventas y controlar los permisos.
    public ConsultaVentaController(
            ConsultaVentaService ventas) {

        this.ventas = ventas;
    }

    // LISTADO COMERCIAL

    // Permite consultar ventas mediante filtros
    // de estado, tipo y paginación.
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
    public ResponseEntity<List<DatosVenta.Resumen>>
            listar(

                @RequestParam(required = false)
                EstadoVenta estado,

                @RequestParam(required = false)
                TipoVenta tipo,

                @RequestParam(defaultValue = "0")
                int pagina,

                @RequestParam(defaultValue = "20")
                int limite) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                ventas.listar(
                    estado,
                    tipo,
                    pagina,
                    limite
                )
            );
    }

    // CONSULTA DE VENTAS PROPIAS

    // Permite que el cliente consulte exclusivamente
    // las ventas asociadas a su cuenta.
    @GetMapping("/propias")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<List<DatosVenta.Resumen>>
            listarPropias(

                @RequestParam(defaultValue = "0")
                int pagina,

                @RequestParam(defaultValue = "20")
                int limite) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                ventas.listarPropias(
                    pagina,
                    limite
                )
            );
    }

    // CONSULTA INDIVIDUAL

    // Devuelve el encabezado, los detalles históricos
    // y las promociones aplicadas a una venta.
    @GetMapping("/{idVenta}")
    @PreAuthorize(
        "hasAnyRole('ADMINISTRADOR','VENDEDOR','CLIENTE')"
    )
    public ResponseEntity<DatosVenta.Consulta>
            consultar(
                @PathVariable Long idVenta) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                ventas.consultar(idVenta)
            );
    }
}