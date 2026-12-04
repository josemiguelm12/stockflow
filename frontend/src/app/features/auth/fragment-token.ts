import { Location } from '@angular/common';
import { inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

/** Lee `#token=...` y lo borra de la barra de direcciones antes de cualquier petición. */
export function takeFragmentToken(path: string): string {
  const fragment = inject(ActivatedRoute).snapshot.fragment ?? '';
  const location = inject(Location);
  const token = new URLSearchParams(fragment).get('token') ?? '';
  if (fragment) {
    setTimeout(() => location.replaceState(path));
  }
  return token;
}
