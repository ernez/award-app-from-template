import { defineConfig } from '@hey-api/openapi-ts';

// Everything under src/api/generated comes from the hand-written contract; it is git-ignored and never edited.
export default defineConfig({
  input: '../contract/openapi.json',
  output: 'src/api/generated',
  plugins: [
    '@hey-api/typescript',
    {
      name: '@hey-api/sdk',
      // Responses are parsed with the generated Zod schemas, so a body missing a required field is an error.
      validator: { request: false, response: true },
    },
    '@hey-api/client-fetch',
    '@tanstack/react-query',
    'zod',
  ],
});
