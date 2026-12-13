package com.panclick.security;

import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionBindingEvent;
import jakarta.servlet.http.HttpSessionBindingListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

// Mantiene las sesiones activas de esta instancia, agrupadas por titular.
@Component
public class RegistroSesiones {
    private static final String VINCULO = RegistroSesiones.class.getName();
    private final Map<Long, Set<HttpSession>> sesiones = new HashMap<>();

    // Distingue una sesión autenticada de la sesión anónima usada para obtener CSRF.
    public boolean estaRegistrada(HttpSession sesion) {
        return sesion.getAttribute(VINCULO) != null;
    }

    // El contenedor retira el vínculo al cerrar, sustituir o expirar la sesión.
    public void registrar(Long titular, HttpSession sesion) {
        sesion.setAttribute(VINCULO, new HttpSessionBindingListener() {
            // Incorpora la sesión al índice mientras existe el atributo.
            @Override public void valueBound(HttpSessionBindingEvent evento) {
                synchronized (sesiones) {
                    sesiones.computeIfAbsent(titular, id -> new HashSet<>()).add(sesion);
                }
            }

            // Libera la referencia y elimina los grupos que quedan vacíos.
            @Override public void valueUnbound(HttpSessionBindingEvent evento) {
                synchronized (sesiones) {
                    Set<HttpSession> grupo = sesiones.get(titular);
                    if (grupo != null && grupo.remove(sesion) && grupo.isEmpty()) {
                        sesiones.remove(titular);
                    }
                }
            }
        });
        // Si falla el commit del login, tampoco debe sobrevivir la sesión recién creada.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int estado) {
                    if (estado != STATUS_COMMITTED) invalidar(sesion);
                }
            });
        }
    }

    // Captura las sesiones bajo el bloqueo de la fila del usuario. Una sesión de un
    // login posterior al commit queda fuera de la captura aunque coincidan los hilos.
    public void revocarAlConfirmar(Long titular) {
        Set<HttpSession> anteriores;
        synchronized (sesiones) {
            anteriores = Set.copyOf(sesiones.getOrDefault(titular, Set.of()));
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            // Un rollback conserva todas las sesiones anteriores.
            @Override public void afterCommit() {
                anteriores.forEach(RegistroSesiones::invalidar);
            }
        });
    }

    // El contenedor o un cierre simultáneo pueden haber invalidado la sesión antes.
    private static void invalidar(HttpSession sesion) {
        try {
            sesion.invalidate();
        } catch (IllegalStateException yaCerrada) {
            // La sesión ya no admite solicitudes.
        }
    }
}
