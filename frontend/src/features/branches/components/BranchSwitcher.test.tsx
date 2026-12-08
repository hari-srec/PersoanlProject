import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import type { RouteObject } from 'react-router';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { BRANCHES, branchStaff } from '../../../test/msw/adminFixtures';
import { session } from '../../../test/msw/authFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';
import { useCurrentBranch } from '../hooks/useCurrentBranch';
import { BranchSwitcher } from './BranchSwitcher';

const KEY = 'bakeflow.branch.4';

function PathProbe() {
  const { branchPath } = useCurrentBranch();
  return <p data-testid="path">{branchPath('/inventory') ?? 'none'}</p>;
}

const probeRoutes: RouteObject[] = [
  {
    path: '/',
    element: (
      <>
        <BranchSwitcher />
        <PathProbe />
      </>
    ),
  },
];

function serveBranches(branches: typeof BRANCHES) {
  server.use(http.get('*/api/v1/branches', () => HttpResponse.json(branches)));
}

describe('BranchSwitcher', () => {
  beforeEach(() => {
    window.localStorage.clear();
    authStore.setSession(session('t', branchStaff()));
  });

  it('shows only the branch name when one branch is accessible', async () => {
    serveBranches([BRANCHES[1]!]);
    renderRoutes(probeRoutes, '/');
    expect(await screen.findByLabelText('Current branch')).toHaveTextContent('T. Nagar (TNG)');
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
  });

  it('lists the active branches, remembers the choice and updates branch-scoped paths', async () => {
    serveBranches(BRANCHES);
    renderRoutes(probeRoutes, '/');
    const select = await screen.findByRole('combobox', { name: 'Branch' });
    expect(screen.getAllByRole('option').map((o) => o.textContent)).toEqual([
      'Anna Nagar (ANN)',
      'T. Nagar (TNG)',
    ]);
    expect(screen.getByTestId('path')).toHaveTextContent('/branches/1/inventory');

    await userEvent.setup().selectOptions(select, '2');

    expect(window.localStorage.getItem(KEY)).toBe('2');
    await waitFor(() =>
      expect(screen.getByTestId('path')).toHaveTextContent('/branches/2/inventory'),
    );
  });

  it.each([
    ['unknown or unassigned', '99'],
    ['deactivated', '3'],
    ['garbage', 'not-a-number'],
  ])('falls back to the first accessible branch for a %s stored ID', async (_case, stored) => {
    window.localStorage.setItem(KEY, stored);
    serveBranches(BRANCHES);
    renderRoutes(probeRoutes, '/');
    expect(await screen.findByRole('combobox', { name: 'Branch' })).toHaveValue('1');
  });

  it('restores a valid stored branch and shows it in the header of the app', async () => {
    window.localStorage.setItem(KEY, '2');
    serveBranches(BRANCHES);
    renderRoutes(routes, '/');
    expect(await screen.findByRole('combobox', { name: 'Branch' })).toHaveValue('2');
    expect(await screen.findByText(/at T\. Nagar/)).toBeInTheDocument();
  });

  it('tells branch staff without an active branch', async () => {
    serveBranches([]);
    renderRoutes(routes, '/');
    expect(await screen.findByText(/not assigned to an active branch/)).toBeInTheDocument();
  });
});
