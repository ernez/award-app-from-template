import js from '@eslint/js';
import reactHooks from 'eslint-plugin-react-hooks';
import globals from 'globals';
import tseslint from 'typescript-eslint';

export default tseslint.config(
  {
    // Generated code is never linted or edited; output folders are not source.
    ignores: ['dist', 'coverage', 'src/api/generated', 'playwright-report', 'test-results'],
  },
  js.configs.recommended,
  // Type information stays off: it keeps lint fast and tsc already checks types.
  tseslint.configs.recommended,
  reactHooks.configs.flat.recommended,
  {
    files: ['**/*.{ts,tsx,js,mjs}'],
    languageOptions: { globals: { ...globals.browser, ...globals.node } },
    rules: {
      'no-restricted-syntax': [
        'error',
        {
          selector: "JSXAttribute[name.name='dangerouslySetInnerHTML']",
          message: 'dangerouslySetInnerHTML is banned: render text through React so it is escaped.',
        },
      ],
    },
  },
);
