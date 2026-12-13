/** Constant-time comparison of the app's bearer token with the APP_TOKEN secret. */
export function isAuthorized(header: string | null, expected: string | undefined): boolean {
  if (!expected) return false; // refuse everything until a token is configured
  if (!header?.startsWith('Bearer ')) return false;
  const given = header.slice('Bearer '.length);
  if (given.length !== expected.length) return false;
  let diff = 0;
  for (let i = 0; i < given.length; i++) diff |= given.charCodeAt(i) ^ expected.charCodeAt(i);
  return diff === 0;
}
