/** A provider call failed. [status] is the HTTP status to report to the app. */
export class ProviderError extends Error {
  readonly status: number;
  readonly code: string;

  constructor(message: string, status: number, code = 'provider_error') {
    super(message);
    this.status = status;
    this.code = code;
  }
}
