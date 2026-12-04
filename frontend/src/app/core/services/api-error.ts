import { HttpErrorResponse } from '@angular/common/http';

/** Traduce un error HTTP a un mensaje en español sin mostrar detalles internos. */
export function errorMessage(error: unknown, overrides: Partial<Record<number, string>> = {}): string {
  if (!(error instanceof HttpErrorResponse)) {
    return 'Ocurrió un error inesperado.';
  }
  const custom = overrides[error.status];
  if (custom) {
    return `${custom} (HTTP ${error.status})`;
  }
  const messages: Record<number, string> = {
    0: 'No hay conexión con el servidor.',
    400: 'La solicitud contiene datos no válidos.',
    401: 'Su sesión no es válida. Inicie sesión de nuevo.',
    403: 'No tiene permiso para realizar esta operación.',
    404: 'El recurso solicitado no existe.',
    409: 'La operación no está permitida en el estado actual.',
    413: 'El archivo supera el tamaño máximo permitido.',
    429: 'Demasiadas solicitudes. Espere un minuto e inténtelo de nuevo.',
    503: 'El servicio externo no está disponible en este momento.',
    504: 'El servicio externo tardó demasiado en responder.',
  };
  const text = messages[error.status] ?? 'El servidor no pudo completar la operación.';
  return error.status === 0 ? text : `${text} (HTTP ${error.status})`;
}
