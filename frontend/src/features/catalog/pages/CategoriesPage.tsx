import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import {
  ErrorNotice,
  PageTitle,
  buttonClass,
  secondaryButtonClass,
} from '../../admin/components/ui';
import { catalogApi } from '../api/catalogApi';
import { catalogKeys } from '../api/catalogKeys';
import type { Category } from '../types';

/** Categories of the organization (catalog-api.md §3): create, rename, reorder, deactivate. */
export function CategoriesPage() {
  const queryClient = useQueryClient();
  const query = useQuery<Category[], ApiError>({
    queryKey: catalogKeys.categories(),
    queryFn: catalogApi.categories,
  });
  const [name, setName] = useState('');
  const [error, setError] = useState<ApiError | null>(null);
  const categories = query.data ?? [];

  const run = async (action: () => Promise<unknown>) => {
    setError(null);
    try {
      await action();
      await queryClient.invalidateQueries({ queryKey: catalogKeys.categories() });
    } catch (e) {
      setError(toApiError(e));
    }
  };

  const move = (index: number, delta: number) => {
    const ids = categories.map((c) => c.id);
    const target = index + delta;
    if (target < 0 || target >= ids.length) {
      return;
    }
    [ids[index], ids[target]] = [ids[target]!, ids[index]!];
    void run(() => catalogApi.reorderCategories(ids));
  };

  return (
    <section className="space-y-4">
      <PageTitle>Categories</PageTitle>
      <div className="flex gap-2">
        <input
          aria-label="New category name"
          className="border-crust-400 rounded-md border px-3 py-2"
          value={name}
          onChange={(e) => setName(e.target.value)}
        />
        <button
          type="button"
          className={buttonClass}
          disabled={!name.trim()}
          onClick={() =>
            void run(async () => {
              await catalogApi.createCategory(name.trim());
              setName('');
            })
          }
        >
          Add category
        </button>
      </div>
      <ErrorNotice
        error={error ?? query.error}
        onReload={() => void query.refetch().then(() => setError(null))}
      />
      <ul className="divide-cream-200 divide-y">
        {categories.map((c, i) => (
          <li key={c.id} className="flex items-center gap-2 py-2">
            <span className="font-medium">{c.name}</span>
            <span className="text-cocoa-700 text-xs">{c.productCount} products</span>
            {!c.active && <span className="bg-cream-200 rounded px-2 text-xs">Inactive</span>}
            <span className="ml-auto flex gap-1">
              <button
                type="button"
                aria-label={`Move ${c.name} up`}
                className={secondaryButtonClass}
                disabled={i === 0}
                onClick={() => move(i, -1)}
              >
                ↑
              </button>
              <button
                type="button"
                aria-label={`Move ${c.name} down`}
                className={secondaryButtonClass}
                disabled={i === categories.length - 1}
                onClick={() => move(i, 1)}
              >
                ↓
              </button>
              <button
                type="button"
                className={secondaryButtonClass}
                onClick={() =>
                  void run(() => catalogApi.setCategoryActive(c.id, !c.active, c.version))
                }
              >
                {c.active ? 'Deactivate' : 'Reactivate'}
              </button>
            </span>
          </li>
        ))}
      </ul>
    </section>
  );
}
