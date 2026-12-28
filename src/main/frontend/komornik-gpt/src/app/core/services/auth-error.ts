import {HttpErrorResponse} from '@angular/common/http';

export function authErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof HttpErrorResponse) {
    const body: unknown = error.error;
    if (body && typeof body === 'object' && 'message' in body && typeof body.message === 'string' && body.message) {
      return body.message;
    }
  }
  return error instanceof Error && error.message ? error.message : fallback;
}
