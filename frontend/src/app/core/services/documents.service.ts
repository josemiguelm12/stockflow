import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { ExtractionDraft, StoredDocument } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class DocumentsService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/documents';

  list() {
    return this.http.get<StoredDocument[]>(this.base);
  }
  upload(file: File) {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<StoredDocument>(this.base, body);
  }
  download(id: string) {
    return this.http.get(`${this.base}/${id}/download`, { responseType: 'blob' });
  }
  delete(id: string) {
    return this.http.delete<void>(`${this.base}/${id}`);
  }
  extract(id: string) {
    return this.http.post<ExtractionDraft>(`${this.base}/${id}/extract-financial-data`, null);
  }
  draft(id: string) {
    return this.http.get<ExtractionDraft>(`${this.base}/${id}/financial-extraction-draft`);
  }
}
