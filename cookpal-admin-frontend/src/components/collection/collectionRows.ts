import {useCallback, useMemo} from 'react';
import {PagedModel} from '../../api';
import {AsyncData, useAsyncData} from '../../hooks/useAsyncData';
import {useDebounced} from '../../hooks/useDebounced';
import {applyView} from './fieldValues';
import {CollectionView, FieldDefinition, ServerLoader} from './types';

const SEARCH_DELAY_MILLIS = 300;
const NO_PAGE: PagedModel<never> = {content: [], page: {size: 0, number: 0, totalElements: 0, totalPages: 0}};

/** What a collection shows for the reader's view, wherever it is narrowed. */
export interface CollectionRows<T> {
  /** In view order: every match of a list loaded whole, the requested page of one paged on the server. */
  rows: T[];
  total: number;
  matching: number;
  /** What the filters take their options from; empty where the server narrows. */
  optionRows: T[];
  pagedOnServer: boolean;
  status: Pick<AsyncData<unknown>, 'loading' | 'error' | 'reload'>;
}

export function useClientRows<T>(data: AsyncData<T[]>, fields: FieldDefinition<T>[],
    view: CollectionView): CollectionRows<T> {
  const rows = useMemo(() => applyView(fields, [...data.data], view), [data.data, fields, view]);
  return {rows, total: data.data.length, matching: rows.length, optionRows: data.data, pagedOnServer: false,
    status: data};
}

export function useServerRows<T>(server: ServerLoader<T>, view: CollectionView, page: number,
    pageSize: number): CollectionRows<T> {
  const query = useDebounced(view.query, SEARCH_DELAY_MILLIS);
  const {filters, sort} = view;
  const load = useCallback(
      (): Promise<PagedModel<T>> => server({query, filters, sort, page, pageSize}),
      [server, query, filters, sort, page, pageSize],
  );
  const loaded = useAsyncData<PagedModel<T>>(load, NO_PAGE);
  const matching = loaded.data.page.totalElements;
  return {rows: loaded.data.content, total: matching, matching, optionRows: [], pagedOnServer: true,
    status: loaded};
}
