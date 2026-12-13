package com.panclick.pedidos.service;

import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.catalogo.model.Categoria;
import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.Promocion;
import com.panclick.configuracion.model.ConfiguracionTributaria;

// Protege las condiciones comerciales utilizadas
// durante la confirmación de un pedido.
@Service
public class BloqueoComercialPedidoService {

    // DEPENDENCIAS

    private final EntityManager entidades;

    // CONSTRUCTOR

    // Inyecta el administrador de entidades utilizado
    // para adquirir bloqueos directamente en MySQL.
    public BloqueoComercialPedidoService(
            EntityManager entidades) {

        this.entidades = entidades;
    }

    // BLOQUEOS COMERCIALES

    // Adquiere los bloqueos dentro de la transacción
    // principal de confirmación.
    @Transactional(propagation = Propagation.MANDATORY)
    public void bloquearCatalogo() {

        if (TransactionSynchronizationManager
                .isCurrentTransactionReadOnly()) {

            throw new IllegalStateException(
                "Se requiere una transacción de escritura"
            );
        }

        // Conserva un orden determinista de adquisición.
        bloquearPromociones();
        bloquearCategorias();
        bloquearProductos();
        bloquearConfiguracionesTributarias();
    }

    // Protege las promociones existentes mientras
    // se recalculan las condiciones comerciales.
    private void bloquearPromociones() {

        List<Long> identificadores = entidades.createQuery(
            "SELECT p.idPromocion FROM Promocion p "
            + "ORDER BY p.idPromocion",
            Long.class
        ).getResultList();

        for (Long id : identificadores) {

            bloquear(
                Promocion.class,
                id,
                LockModeType.PESSIMISTIC_READ
            );
        }
    }

    // Protege las categorías antes de bloquear
    // los productos que pertenecen a ellas.
    private void bloquearCategorias() {

        List<Long> identificadores = entidades.createQuery(
            "SELECT c.idCategoria FROM Categoria c "
            + "ORDER BY c.idCategoria",
            Long.class
        ).getResultList();

        for (Long id : identificadores) {

            bloquear(
                Categoria.class,
                id,
                LockModeType.PESSIMISTIC_READ
            );
        }
    }

    // Protege los productos contra cambios simultáneos
    // de precios, disponibilidad e inventario.
    private void bloquearProductos() {

        List<Long> identificadores = entidades.createQuery(
            "SELECT p.idProducto FROM Producto p "
            + "ORDER BY p.idProducto",
            Long.class
        ).getResultList();

        for (Long id : identificadores) {

            bloquear(
                Producto.class,
                id,
                LockModeType.PESSIMISTIC_WRITE
            );
        }
    }

    // Protege las configuraciones tributarias existentes
    // contra cambios durante el cálculo de importes.
    private void bloquearConfiguracionesTributarias() {

        List<Long> identificadores = entidades.createQuery(
            "SELECT c.idConfiguracionTributaria "
            + "FROM ConfiguracionTributaria c "
            + "ORDER BY c.idConfiguracionTributaria",
            Long.class
        ).getResultList();

        for (Long id : identificadores) {

            bloquear(
                ConfiguracionTributaria.class,
                id,
                LockModeType.PESSIMISTIC_READ
            );
        }
    }

    // Recupera y actualiza una entidad bajo bloqueo
    // para evitar utilizar información desactualizada
    // del contexto de persistencia.
    private <T> void bloquear(
            Class<T> tipo,
            Long id,
            LockModeType modo) {

        T entidad = entidades.find(
            tipo,
            id,
            modo
        );

        if (entidad == null) {

            throw new IllegalStateException(
                "Las condiciones comerciales cambiaron"
            );
        }

        entidades.refresh(
            entidad,
            modo
        );
    }
}