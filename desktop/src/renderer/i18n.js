// Translations: the Android app's strings (shared) plus a few desktop-only strings.
import android from './gen/android-strings.js';
import desktop from './desktop-strings.js';

export const LANGUAGES = [
  { tag: 'en', native: 'English', english: 'English' },
  { tag: 'ta', native: 'தமிழ்', english: 'Tamil' },
  { tag: 'hi', native: 'हिन्दी', english: 'Hindi' },
  { tag: 'es', native: 'Español', english: 'Spanish' },
];

let lang = 'en';
export const getLang = () => lang;
export function setLang(tag) {
  lang = LANGUAGES.some((l) => l.tag === tag) ? tag : 'en';
  document.documentElement.lang = lang;
}

/** Android-style placeholders: %1$s, %2$d, %s, %d. */
function format(text, args) {
  let i = 0;
  return text.replace(/%(?:(\d+)\$)?([sd])/g, (_, pos) => {
    const v = args[pos ? Number(pos) - 1 : i++];
    return v === undefined ? '' : String(v);
  });
}

function raw(key, l) {
  return desktop[l]?.[key] ?? android[l]?.strings?.[key];
}

/** Translated text for `key` (falls back to English, then to the key itself). */
export function t(key, ...args) {
  const text = raw(key, lang) ?? raw(key, 'en') ?? key;
  return format(text, args);
}

/** String arrays (e.g. study tips). */
export function tArray(key) {
  return android[lang]?.arrays?.[key] ?? android.en.arrays[key] ?? [];
}

/** Plurals: "1 day" / "3 days". */
export function tPlural(key, n) {
  const forms = android[lang]?.plurals?.[key] ?? android.en.plurals[key] ?? {};
  const text = (n === 1 ? forms.one : forms.other) ?? forms.other ?? String(n);
  return format(text, [n]);
}

export function languageName(tag) {
  const l = LANGUAGES.find((x) => x.tag === tag) ?? LANGUAGES[0];
  return l.english;
}
