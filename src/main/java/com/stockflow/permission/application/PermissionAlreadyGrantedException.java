package com.stockflow.permission.application;

/** El solicitante ya tiene el permiso: la solicitud no puede aplicarse otra vez y queda como estaba. */
public class PermissionAlreadyGrantedException extends RuntimeException {

    public PermissionAlreadyGrantedException() {
        super("Permission already granted");
    }
}
