import {SelectFieldDefinition} from './types';

/** The language a name users wrote is in: their account may not say, and it may be another anyway. */
export const nameLanguageField = <V extends {language: string}>(languages: string[]): SelectFieldDefinition<V> => ({
  name: 'language',
  label: 'Language of the name',
  type: 'select',
  required: true,
  options: languages.map((language) => ({value: language, label: language})),
});
