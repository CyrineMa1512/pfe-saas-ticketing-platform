import { useEffect, useState, type FormEvent, type ReactElement } from 'react';
import { ApiError, get, post } from '../../../shared/services/api';
import { useAuth } from '../../../shared/hooks/useAuth';

interface TicketMember {
  membershipId: string;
  displayName: string;
  email: string;
}

interface Ticket {
  id: string;
  title: string;
  description: string;
  category: string | null;
  priority: 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';
  status: 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED';
  createdAt: string;
  updatedAt: string;
  assignedAgent: TicketMember | null;
  creator: TicketMember | null;
  commentCount: number;
}

interface TicketPage {
  content: Ticket[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

const STATUS_OPTIONS: { value: string; label: string }[] = [
  { value: '', label: 'All' },
  { value: 'OPEN', label: 'Open' },
  { value: 'IN_PROGRESS', label: 'In Progress' },
  { value: 'RESOLVED', label: 'Resolved' },
];

const PRIORITY_OPTIONS: { value: string; label: string }[] = [
  { value: '', label: 'All' },
  { value: 'LOW', label: 'Low' },
  { value: 'MEDIUM', label: 'Medium' },
  { value: 'HIGH', label: 'High' },
  { value: 'URGENT', label: 'Urgent' },
];

function formatDate(value: string): string {
  try {
    return new Date(value).toLocaleDateString('en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric',
    });
  } catch {
    return value;
  }
}

function shortRef(id: string): string {
  return `#${id.slice(0, 8)}`;
}

function priorityClass(priority: Ticket['priority']): string {
  switch (priority) {
    case 'URGENT':
      return 'badge-priority badge-priority-urgent';
    case 'HIGH':
      return 'badge-priority badge-priority-high';
    case 'MEDIUM':
      return 'badge-priority badge-priority-medium';
    default:
      return 'badge-priority badge-priority-low';
  }
}

function statusClass(status: Ticket['status']): string {
  switch (status) {
    case 'OPEN':
      return 'badge-status badge-status-open';
    case 'IN_PROGRESS':
      return 'badge-status badge-status-progress';
    case 'RESOLVED':
      return 'badge-status badge-status-resolved';
    default:
      return 'badge-status badge-status-closed';
  }
}

function statusLabel(status: Ticket['status']): string {
  switch (status) {
    case 'OPEN':
      return 'Open';
    case 'IN_PROGRESS':
      return 'In Progress';
    case 'RESOLVED':
      return 'Resolved';
    case 'CLOSED':
      return 'Closed';
    default:
      return status;
  }
}

export function TicketsPage(): ReactElement {
  const { user } = useAuth();
  const memberships = user?.memberships ?? [];
  const [tenantId, setTenantId] = useState<string>(memberships[0]?.tenantId ?? '');
  const [status, setStatus] = useState<string>('');
  const [priority, setPriority] = useState<string>('');
  const [searchInput, setSearchInput] = useState('');
  const [search, setSearch] = useState('');

  const [tickets, setTickets] = useState<Ticket[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [selected, setSelected] = useState<Ticket | null>(null);

  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [createTitle, setCreateTitle] = useState('');
  const [createDescription, setCreateDescription] = useState('');
  const [createCategory, setCreateCategory] = useState('');
  const [createPriority, setCreatePriority] = useState<'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'>('MEDIUM');
  const [createFieldErrors, setCreateFieldErrors] = useState<{
    title?: string;
    description?: string;
    category?: string;
    priority?: string;
  }>({});
  const [createFormError, setCreateFormError] = useState<string | null>(null);
  const [createSubmitting, setCreateSubmitting] = useState(false);
  const [refreshTick, setRefreshTick] = useState(0);

  // Keep tenantId in sync if memberships load later.
  useEffect(() => {
    if (!tenantId && memberships.length > 0) {
      setTenantId(memberships[0].tenantId);
    }
  }, [memberships, tenantId]);

  useEffect(() => {
    if (!tenantId) return;
    let cancelled = false;
    const load = async () => {
      setLoading(true);
      setError(null);
      try {
        const params = new URLSearchParams();
        if (status) params.set('status', status);
        if (priority) params.set('priority', priority);
        if (search.trim()) params.set('search', search.trim());
        params.set('sortBy', 'createdAt');
        params.set('direction', 'desc');
        params.set('page', '0');
        params.set('size', '50');
        const result = await get<TicketPage>(`/tenants/${tenantId}/tickets?${params.toString()}`);
        if (cancelled) return;
        setTickets(result.content ?? []);
        setTotalElements(result.totalElements ?? 0);
      } catch (err) {
        if (cancelled) return;
        if (err instanceof ApiError) {
          setError(err.message);
        } else {
          setError('Something went wrong. Please try again.');
        }
        setTickets([]);
      } finally {
        if (!cancelled) setLoading(false);
      }
    };
    void load();
    return () => {
      cancelled = true;
    };
  }, [tenantId, status, priority, search, refreshTick]);

  const handleSearchSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSearch(searchInput);
  };

  const validateCreate = (): boolean => {
    const errors: { title?: string; description?: string; category?: string; priority?: string } = {};
    if (!createTitle.trim()) {
      errors.title = 'Subject is required';
    } else if (createTitle.trim().length > 200) {
      errors.title = 'Subject must be at most 200 characters';
    }
    if (!createDescription.trim()) {
      errors.description = 'Description is required';
    } else if (createDescription.trim().length > 10000) {
      errors.description = 'Description must be at most 10000 characters';
    }
    if (!createCategory.trim()) {
      errors.category = 'Category is required';
    } else if (createCategory.trim().length > 100) {
      errors.category = 'Category must be at most 100 characters';
    }
    if (!createPriority) {
      errors.priority = 'Priority is required';
    }
    setCreateFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleCreateSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setCreateFormError(null);
    if (createSubmitting) return;
    if (!validateCreate()) return;
    if (!tenantId) {
      setCreateFormError('A tenant is required to create a ticket.');
      return;
    }
    setCreateSubmitting(true);
    try {
      await post(`/tenants/${tenantId}/tickets`, {
        title: createTitle.trim(),
        description: createDescription.trim(),
        category: createCategory.trim(),
        priority: createPriority,
      });
      setIsCreateOpen(false);
      setCreateTitle('');
      setCreateDescription('');
      setCreateCategory('');
      setCreatePriority('MEDIUM');
      setCreateFieldErrors({});
      setCreateFormError(null);
      setRefreshTick((t) => t + 1);
    } catch (err) {
      if (err instanceof ApiError) {
        setCreateFormError(err.message);
      } else {
        setCreateFormError('Something went wrong. Please try again.');
      }
    } finally {
      setCreateSubmitting(false);
    }
  };

  const openCreate = () => {
    setCreateFormError(null);
    setCreateFieldErrors({});
    setIsCreateOpen(true);
  };

  if (memberships.length === 0) {
    return (
      <div className="tickets-page">
        <header className="page-header page-header-row">
          <div>
            <h1 className="page-title">Tickets</h1>
            <p className="page-description">Manage and track support requests.</p>
          </div>
        </header>
        <div className="empty-state">
          <p>No tenant membership available. Ticket data requires a tenant context, which is not yet selected.</p>
        </div>
      </div>
    );
  }

  return (
    <div className="tickets-page">
      <header className="page-header page-header-row">
        <div>
          <h1 className="page-title">Tickets</h1>
          <p className="page-description">Manage and track support requests.</p>
        </div>
        <button type="button" className="create-ticket-button" onClick={openCreate}>
          + Create Ticket
        </button>
      </header>

      <div className="tickets-toolbar">
        <form className="tickets-search" onSubmit={handleSearchSubmit}>
          <input
            type="text"
            placeholder="Search by subject or reference"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            aria-label="Search tickets"
          />
          <button type="submit" className="tickets-search-button">Search</button>
        </form>

        {memberships.length > 1 && (
          <label className="tickets-filter">
            <span>Tenant</span>
            <select value={tenantId} onChange={(e) => setTenantId(e.target.value)}>
              {memberships.map((m) => (
                <option key={m.tenantId} value={m.tenantId}>
                  {m.tenantName}
                </option>
              ))}
            </select>
          </label>
        )}

        <label className="tickets-filter">
          <span>Status</span>
          <select value={status} onChange={(e) => setStatus(e.target.value)}>
            {STATUS_OPTIONS.map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        </label>

        <label className="tickets-filter">
          <span>Priority</span>
          <select value={priority} onChange={(e) => setPriority(e.target.value)}>
            {PRIORITY_OPTIONS.map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        </label>
      </div>

      {loading && (
        <div className="loading-state" role="status" aria-live="polite">
          <span className="loading-spinner" aria-hidden="true" />
          <span>Loading tickets...</span>
        </div>
      )}

      {error && (
        <div className="error-state" role="alert">
          {error}
        </div>
      )}

      {!loading && !error && tickets.length === 0 && (
        <div className="empty-state">
          <p>No tickets found for the selected filters.</p>
        </div>
      )}

      {!loading && !error && tickets.length > 0 && (
        <>
          <p className="tickets-count">
            Showing {tickets.length} of {totalElements} ticket{totalElements === 1 ? '' : 's'}
          </p>
          <div className="tickets-table-wrap">
            <table className="tickets-table">
              <thead>
                <tr>
                  <th>Reference</th>
                  <th>Subject</th>
                  <th>Status</th>
                  <th>Priority</th>
                  <th>Created</th>
                  <th>Assigned agent</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {tickets.map((ticket) => (
                  <tr key={ticket.id}>
                    <td className="ticket-ref-cell">{shortRef(ticket.id)}</td>
                    <td className="ticket-subject-cell">{ticket.title}</td>
                    <td>
                      <span className={statusClass(ticket.status)}>{statusLabel(ticket.status)}</span>
                    </td>
                    <td>
                      <span className={priorityClass(ticket.priority)}>{ticket.priority}</span>
                    </td>
                    <td>{formatDate(ticket.createdAt)}</td>
                    <td>{ticket.assignedAgent ? ticket.assignedAgent.displayName : 'Unassigned'}</td>
                    <td>
                      <button
                        type="button"
                        className="ticket-view-button"
                        onClick={() => setSelected(ticket)}
                      >
                        View
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}

      {isCreateOpen && (
        <div className="modal-backdrop" onClick={() => !createSubmitting && setIsCreateOpen(false)} role="presentation">
          <div className="modal-card" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h2 className="modal-title">Create Ticket</h2>
              <button type="button" className="modal-close" onClick={() => !createSubmitting && setIsCreateOpen(false)} aria-label="Close">
                ×
              </button>
            </div>
            <form onSubmit={handleCreateSubmit} noValidate>
              {createFormError && <div className="error-state" role="alert">{createFormError}</div>}
              <div className="auth-field">
                <label htmlFor="create-title">Subject</label>
                <input
                  id="create-title"
                  type="text"
                  value={createTitle}
                  onChange={(e) => setCreateTitle(e.target.value)}
                  placeholder="Short summary of the issue"
                  className={createFieldErrors.title ? 'error' : undefined}
                  disabled={createSubmitting}
                />
                {createFieldErrors.title && <p className="auth-hint">{createFieldErrors.title}</p>}
              </div>
              <div className="auth-field">
                <label htmlFor="create-description">Description</label>
                <textarea
                  id="create-description"
                  value={createDescription}
                  onChange={(e) => setCreateDescription(e.target.value)}
                  placeholder="Describe the issue in detail"
                  className={createFieldErrors.description ? 'error' : undefined}
                  disabled={createSubmitting}
                  rows={4}
                />
                {createFieldErrors.description && <p className="auth-hint">{createFieldErrors.description}</p>}
              </div>
              <div className="auth-field">
                <label htmlFor="create-category">Category</label>
                <input
                  id="create-category"
                  type="text"
                  value={createCategory}
                  onChange={(e) => setCreateCategory(e.target.value)}
                  placeholder="e.g. Billing, Account, Technical"
                  className={createFieldErrors.category ? 'error' : undefined}
                  disabled={createSubmitting}
                />
                {createFieldErrors.category && <p className="auth-hint">{createFieldErrors.category}</p>}
              </div>
              <div className="auth-field">
                <label htmlFor="create-priority">Priority</label>
                <select
                  id="create-priority"
                  value={createPriority}
                  onChange={(e) => setCreatePriority(e.target.value as 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT')}
                  className={createFieldErrors.priority ? 'error' : undefined}
                  disabled={createSubmitting}
                >
                  <option value="LOW">Low</option>
                  <option value="MEDIUM">Medium</option>
                  <option value="HIGH">High</option>
                  <option value="URGENT">Urgent</option>
                </select>
                {createFieldErrors.priority && <p className="auth-hint">{createFieldErrors.priority}</p>}
              </div>
              <div className="modal-actions">
                <button
                  type="button"
                  className="modal-cancel-button"
                  onClick={() => !createSubmitting && setIsCreateOpen(false)}
                  disabled={createSubmitting}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="auth-button modal-submit-button"
                  disabled={createSubmitting}
                >
                  {createSubmitting ? 'Creating...' : 'Create Ticket'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {selected && (
        <div className="modal-backdrop" onClick={() => setSelected(null)} role="presentation">
          <div className="modal-card" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h2 className="modal-title">{selected.title}</h2>
              <button type="button" className="modal-close" onClick={() => setSelected(null)} aria-label="Close">
                ×
              </button>
            </div>
            <div className="modal-body">
              <div className="modal-row">
                <span className="modal-label">Reference</span>
                <span className="modal-value">{shortRef(selected.id)}</span>
              </div>
              <div className="modal-row">
                <span className="modal-label">Status</span>
                <span className={statusClass(selected.status)}>{statusLabel(selected.status)}</span>
              </div>
              <div className="modal-row">
                <span className="modal-label">Priority</span>
                <span className={priorityClass(selected.priority)}>{selected.priority}</span>
              </div>
              <div className="modal-row">
                <span className="modal-label">Category</span>
                <span className="modal-value">{selected.category ?? '—'}</span>
              </div>
              <div className="modal-row">
                <span className="modal-label">Created</span>
                <span className="modal-value">{formatDate(selected.createdAt)}</span>
              </div>
              <div className="modal-row">
                <span className="modal-label">Updated</span>
                <span className="modal-value">{formatDate(selected.updatedAt)}</span>
              </div>
              <div className="modal-row">
                <span className="modal-label">Creator</span>
                <span className="modal-value">{selected.creator ? selected.creator.displayName : '—'}</span>
              </div>
              <div className="modal-row">
                <span className="modal-label">Assigned agent</span>
                <span className="modal-value">{selected.assignedAgent ? selected.assignedAgent.displayName : 'Unassigned'}</span>
              </div>
              <div className="modal-row">
                <span className="modal-label">Comments</span>
                <span className="modal-value">{selected.commentCount}</span>
              </div>
              {selected.description && (
                <div className="modal-description">
                  <span className="modal-label">Description</span>
                  <p>{selected.description}</p>
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
