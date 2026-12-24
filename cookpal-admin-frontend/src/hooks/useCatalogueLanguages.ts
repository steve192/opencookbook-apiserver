import {CatalogueApi} from '../api';
import {useAsyncData} from './useAsyncData';

const loadLanguages = () => CatalogueApi.dataset().then((dataset) => dataset.languages);

/** The languages the catalogue names foods in. */
export const useCatalogueLanguages = (): string[] => useAsyncData(loadLanguages, []).data;
