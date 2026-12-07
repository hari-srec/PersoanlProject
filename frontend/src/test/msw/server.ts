import { setupServer } from 'msw/node';

/** API mock server for tests. Each test registers the handlers it needs with server.use(...). */
export const server = setupServer();
