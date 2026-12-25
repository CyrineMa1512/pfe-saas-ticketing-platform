import { type ReactElement } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../shared/hooks/useAuth';

interface SampleTicket {
  ref: string;
  subject: string;
  user: string;
  date: string;
  priority: 'High' | 'Medium' | 'Low';
  status: 'Open' | 'In Progress' | 'Resolved';
}

const SAMPLE_TICKETS: SampleTicket[] = [
  { ref: 'TCK-1042', subject: 'Cannot reset password email not arriving', user: 'Sarah Chen', date: 'Dec 23, 2026', priority: 'Medium', status: 'Open' },
  { ref: 'TCK-1041', subject: 'Billing page shows incorrect invoice total', user: 'Marcus Webb', date: 'Dec 22, 2026', priority: 'High', status: 'In Progress' },
  { ref: 'TCK-1040', subject: 'Dark mode toggle not saving preference', user: 'Aisha Patel', date: 'Dec 22, 2026', priority: 'Low', status: 'Resolved' },
  { ref: 'TCK-1039', subject: 'Export to CSV missing attachment column', user: 'Daniel Ortiz', date: 'Dec 21, 2026', priority: 'Medium', status: 'Open' },
];

interface ActivityItem {
  icon: ReactElement;
  title: string;
  detail: string;
  time: string;
}

const ACTIVITY: ActivityItem[] = [
  { icon: <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M12 5v14M5 12h14" /></svg>, title: 'New ticket created', detail: 'TCK-1042 by Sarah Chen', time: '2 hours ago' },
  { icon: <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M20 6 9 17l-5-5" /></svg>, title: 'Ticket assigned', detail: 'TCK-1041 assigned to an agent', time: '4 hours ago' },
  { icon: <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><circle cx="12" cy="12" r="10" /><path d="m9 12 2 2 4-4" /></svg>, title: 'Ticket resolved', detail: 'TCK-1040 marked as resolved', time: 'Yesterday' },
];

function TicketIcon() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M4 8a2 2 0 0 0-2 2v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a2 2 0 0 0-2-2" />
      <path d="M4 8V6a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v2" />
      <path d="M6 14v4a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2v-4" />
    </svg>
  );
}

function OpenCircleIcon() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="12" cy="12" r="9" />
      <circle cx="12" cy="12" r="3" fill="currentColor" stroke="none" />
    </svg>
  );
}

function ClockIcon() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="12" cy="12" r="9" />
      <path d="M12 7v5l3 2" />
    </svg>
  );
}

function CheckCircleIcon() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="12" cy="12" r="9" />
      <path d="m8.5 12.5 2.5 2.5 4.5-5" />
    </svg>
  );
}

function PlusIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M12 5v14M5 12h14" />
    </svg>
  );
}

function ListIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <line x1="8" y1="6" x2="21" y2="6" />
      <line x1="8" y1="12" x2="21" y2="12" />
      <line x1="8" y1="18" x2="21" y2="18" />
      <line x1="3" y1="6" x2="3.01" y2="6" />
      <line x1="3" y1="12" x2="3.01" y2="12" />
      <line x1="3" y1="18" x2="3.01" y2="18" />
    </svg>
  );
}

function UsersIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2" />
      <circle cx="9" cy="7" r="4" />
      <path d="M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75" />
    </svg>
  );
}

function BellIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9" />
      <path d="M13.73 21a2 2 0 0 1-3.46 0" />
    </svg>
  );
}

function priorityClass(priority: SampleTicket['priority']): string {
  switch (priority) {
    case 'High':
      return 'badge-priority badge-priority-high';
    case 'Medium':
      return 'badge-priority badge-priority-medium';
    default:
      return 'badge-priority badge-priority-low';
  }
}

function statusClass(status: SampleTicket['status']): string {
  switch (status) {
    case 'Open':
      return 'badge-status badge-status-open';
    case 'In Progress':
      return 'badge-status badge-status-progress';
    default:
      return 'badge-status badge-status-resolved';
  }
}

export function HomePage(): ReactElement {
  const { user } = useAuth();
  const displayName = user?.displayName ?? 'there';
  const today = new Date().toLocaleDateString('en-US', {
    weekday: 'long',
    month: 'long',
    day: 'numeric',
    year: 'numeric',
  });

  return (
    <div className="dashboard">
      <header className="dashboard-header">
        <div className="dashboard-header-left">
          <nav className="breadcrumb" aria-label="Breadcrumb">
            <span>Workspace</span>
            <span className="breadcrumb-separator" aria-hidden="true">/</span>
            <span className="breadcrumb-current">Overview</span>
          </nav>
          <h1 className="dashboard-title">Good morning, {displayName}</h1>
          <p className="dashboard-subtitle">Here's what's happening in your support workspace.</p>
        </div>
        <div className="dashboard-header-right">
          <div className="dashboard-date-pill">
            <span>{today}</span>
            <span className="dashboard-filter" aria-hidden="true">Last 30 days ▾</span>
          </div>
          <button type="button" className="notification-button" aria-label="Notifications">
            <BellIcon />
            <span className="notification-dot" aria-hidden="true" />
          </button>
        </div>
      </header>

      <section className="demo-banner" role="status">
        <span className="demo-badge">Sample data</span>
        <span>Statistics, tickets, and activity shown below are demo content and do not represent real backend information.</span>
      </section>

      <section className="stats-grid" aria-label="Support statistics">
        <article className="stat-card">
          <div className="stat-icon stat-icon-neutral"><TicketIcon /></div>
          <div className="stat-body">
            <span className="stat-value">128</span>
            <span className="stat-label">Total Tickets</span>
            <span className="stat-caption">All tickets</span>
          </div>
        </article>
        <article className="stat-card">
          <div className="stat-icon stat-icon-open"><OpenCircleIcon /></div>
          <div className="stat-body">
            <span className="stat-value">42</span>
            <span className="stat-label">Open Tickets</span>
            <span className="stat-caption">Awaiting response</span>
          </div>
        </article>
        <article className="stat-card">
          <div className="stat-icon stat-icon-progress"><ClockIcon /></div>
          <div className="stat-body">
            <span className="stat-value">18</span>
            <span className="stat-label">In Progress</span>
            <span className="stat-caption">Being handled</span>
          </div>
        </article>
        <article className="stat-card">
          <div className="stat-icon stat-icon-resolved"><CheckCircleIcon /></div>
          <div className="stat-body">
            <span className="stat-value">68</span>
            <span className="stat-label">Resolved</span>
            <span className="stat-caption">Closed successfully</span>
          </div>
        </article>
      </section>

      <section className="dashboard-grid">
        <article className="card recent-tickets-card">
          <div className="card-header">
            <div>
              <h2 className="card-title">Recent Tickets</h2>
              <p className="card-subtitle">Latest activity across your support workspace.</p>
            </div>
            <Link to="/tickets" className="card-link">View all →</Link>
          </div>
          <ul className="ticket-list">
            {SAMPLE_TICKETS.map((ticket) => (
              <li key={ticket.ref} className="ticket-row">
                <div className="ticket-main">
                  <span className="ticket-ref">{ticket.ref}</span>
                  <span className="ticket-subject">{ticket.subject}</span>
                </div>
                <div className="ticket-meta">
                  <span className="ticket-user">{ticket.user}</span>
                  <span className="ticket-date">{ticket.date}</span>
                </div>
                <div className="ticket-badges">
                  <span className={priorityClass(ticket.priority)}>{ticket.priority}</span>
                  <span className={statusClass(ticket.status)}>{ticket.status}</span>
                </div>
              </li>
            ))}
          </ul>
        </article>

        <div className="dashboard-side">
          <article className="card distribution-card">
            <div className="card-header">
              <div>
                <h2 className="card-title">Ticket distribution</h2>
                <p className="card-subtitle">Sample split across statuses.</p>
              </div>
            </div>
            <div className="distribution-list">
              <div className="distribution-row">
                <div className="distribution-label">
                  <span>Open</span>
                  <span className="distribution-value">42</span>
                </div>
                <div className="distribution-bar">
                  <div className="distribution-fill distribution-open" style={{ width: '33%' }} />
                </div>
                <span className="distribution-percent">33%</span>
              </div>
              <div className="distribution-row">
                <div className="distribution-label">
                  <span>In Progress</span>
                  <span className="distribution-value">18</span>
                </div>
                <div className="distribution-bar">
                  <div className="distribution-fill distribution-progress" style={{ width: '14%' }} />
                </div>
                <span className="distribution-percent">14%</span>
              </div>
              <div className="distribution-row">
                <div className="distribution-label">
                  <span>Resolved</span>
                  <span className="distribution-value">68</span>
                </div>
                <div className="distribution-bar">
                  <div className="distribution-fill distribution-resolved" style={{ width: '53%' }} />
                </div>
                <span className="distribution-percent">53%</span>
              </div>
            </div>
          </article>

          <article className="card quick-actions-card">
            <div className="card-header">
              <div>
                <h2 className="card-title">Quick actions</h2>
                <p className="card-subtitle">Common tasks at a glance.</p>
              </div>
            </div>
            <ul className="quick-actions-list">
              <li>
                <Link to="/tickets" className="quick-action">
                  <span className="quick-action-icon"><PlusIcon /></span>
                  <span className="quick-action-body">
                    <span className="quick-action-title">Create ticket</span>
                    <span className="quick-action-desc">Open a new support request.</span>
                  </span>
                </Link>
              </li>
              <li>
                <Link to="/tickets" className="quick-action">
                  <span className="quick-action-icon"><ListIcon /></span>
                  <span className="quick-action-body">
                    <span className="quick-action-title">View all tickets</span>
                    <span className="quick-action-desc">Browse the ticket queue.</span>
                  </span>
                </Link>
              </li>
              <li>
                <Link to="/members" className="quick-action">
                  <span className="quick-action-icon"><UsersIcon /></span>
                  <span className="quick-action-body">
                    <span className="quick-action-title">Browse members</span>
                    <span className="quick-action-desc">Manage workspace members.</span>
                  </span>
                </Link>
              </li>
            </ul>
          </article>
        </div>
      </section>

      <section className="card activity-card">
        <div className="card-header">
          <div>
            <h2 className="card-title">Recent activity</h2>
            <p className="card-subtitle">Sample events from your workspace.</p>
          </div>
          <span className="demo-badge">Sample data</span>
        </div>
        <ul className="activity-list">
          {ACTIVITY.map((item, index) => (
            <li key={index} className="activity-row">
              <span className="activity-icon">{item.icon}</span>
              <div className="activity-body">
                <span className="activity-title">{item.title}</span>
                <span className="activity-detail">{item.detail}</span>
              </div>
              <span className="activity-time">{item.time}</span>
            </li>
          ))}
        </ul>
      </section>
    </div>
  );
}
