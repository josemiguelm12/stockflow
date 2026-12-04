import { MatPaginatorIntl } from '@angular/material/paginator';

export function spanishPaginator(): MatPaginatorIntl {
  const intl = new MatPaginatorIntl();
  intl.itemsPerPageLabel = 'Elementos por página';
  intl.nextPageLabel = 'Página siguiente';
  intl.previousPageLabel = 'Página anterior';
  intl.firstPageLabel = 'Primera página';
  intl.lastPageLabel = 'Última página';
  intl.getRangeLabel = (page, size, length) =>
    length === 0 ? '0 de 0' : `${page * size + 1} – ${Math.min((page + 1) * size, length)} de ${length}`;
  return intl;
}
