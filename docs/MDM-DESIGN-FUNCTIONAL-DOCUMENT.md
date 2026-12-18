# MTI Advanced MDM — Design & Functional Document

**Version:** 1.0  
**System:** Meter Data Management (MDM) for AMI smart meters  
**Architecture:** MDM → UDIL API → shared PostgreSQL → MDC → Meter  
**Meter data:** Meter → MDC → shared PostgreSQL → MDM  
**Technology:** Java 21, Spring Boot 3.4, PostgreSQL 16, modern HTML/CSS/JavaScript single-page console  
**Ports:** MDM web/API 18082, UDIL 18081, MDC web 18080, MDC meter listener 4059, Meter Simulator 18095

> Note: Paused migration project `~/workspace/mdm` mein old frontend exact rakhne ka rule tha. Ye naya separate advanced MDM hai, is liye is ka frontend modern sidebar/tabs design hai. Business functionality old `amr_cis` se li gayi hai.

---

## 1. Purpose

Advanced MDM ka kaam sirf readings dikhana nahi hai. Ye complete smart-meter lifecycle manage karta hai:

- DISCO hierarchy aur consumer management
- Meter registration aur UDIL se meter creation
- UDIL profile management
- DCO/RCO aur remote operations
- Parameterization, load management, TOU, sampling
- SCO/MCO connection lifecycle
- PMT/transformer monitoring aur energy graphs
- Billing/readings/reports/export
- Alarms, mute, audit aur system logs
- Users, roles aur module-wise permissions

MDM meter ko direct command nahi bhejta. Har meter command UDIL profile ke through jati hai, database mein pending hoti hai, MDC meter connect honay par execute karta hai, aur MDM transaction status se confirmation leta hai.

---

## 2. Old `amr_cis` Functionality Basis

Old system ke 26 modules check kiye gaye:

| Old module | Advanced MDM mein |
|---|---|
| welcome_login | Login, session, logout |
| dashboard | KPI dashboard, charts, recent alarms/operations |
| hierarchy_management | DISCO → Circle → Division → Subdivision → Grid → Feeder |
| hierarchy_analytics | Feeder/PMT graphs aur summaries |
| customer_management | Customer CRUD, reference, hierarchy, sanctioned load |
| meter_management | Meter registry, single/bulk creation via UDIL |
| global_search | MSN/reference/name/SIM search |
| mute | Alarm mute/acknowledge, live status |
| meter_parameterization | Time sync, sampling, optical, MDI, IP/port, wakeup SIM, TOU, major alarms, APMS |
| dco_rco | Disconnect/reconnect via UDIL `aux_relay_operations` |
| load_management | Sanctioned load import/export, load shedding |
| alarm_management | Events/alarms, severity, ack/mute |
| sco | Service connection order |
| mco | Meter change order |
| data_validation | Search/filter/report validation views; master-file compare future extension |
| pmt_controller | PMT registry, capacity/loading, meters |
| pmt_report_controller | PMT reports/export |
| graphs | Daily load, feeder load, PMT loading, alarm categories |
| system_reports | Billing, communication, operations, alarms, readings |
| data_export | CSV, Excel, PDF date-wise export |
| system_log | Audit trail aur operation logs |
| system_monitoring | Dashboard health, live meters, pending operations |
| user_rights | Roles aur module-wise permissions |
| preferences | User profile/session; password management extension |
| live_actions | Live operation/status refresh |
| config_wizard | Replaced by UDIL Profiles + environment configuration |

`doc.zip` dobara extract karke compare kiya gaya: 68 files purani copy se bilkul same hain, koi new/changed file nahi. Isi documentation ki functionality basis use hui hai.

---

## 3. System Architecture

```text
┌──────────────┐   UDIL API    ┌──────────────┐
│ Advanced MDM │ ────────────► │ UDIL Service │
│  Web/API     │               │ 21 services  │
└──────┬───────┘               └──────┬───────┘
       │                              │
       │        Shared PostgreSQL     │
       └──────────────┬───────────────┘
                      │
               ┌──────▼───────┐   DLMS/TCP 4059   ┌──────────────┐
               │     MDC      │ ◄──────────────── │ Smart Meter /│
               │  Head-End    │                   │  Simulator   │
               └──────────────┘                   └──────────────┘
```

### Data flows

1. **Meter creation:** MDM → UDIL `device_creation` → shared DB → MDC meter registry.
2. **Command:** MDM → UDIL service → `meter_command` pending → meter connect → MDC execute → `transaction_status` level 5 → MDM refresh.
3. **Readings:** Meter → MDC → UDIL tables (`instantaneous_data`, `billing_data`, `monthly_billing_data`, `load_profile_data`, `events`, `meter_visuals`) → MDM reports/graphs.
4. **On-demand:** MDM → UDIL on-demand data/parameter read → MDC queue → result/status.

---

## 4. UDIL Profile Management

Ye MDM ka central integration module hai.

### Profile fields

| Field | Detail |
|---|---|
| Profile name | Example: Local UDIL 3.3.1, Production UDIL |
| UDIL URL | Example: `http://host:18081/api` |
| Username | UDIL authorization username |
| Password | Encrypted store, screen par wapas nahi dikhta |
| Authentication code | Encrypted store |
| Default profile | Ek profile default |
| Active | Profile enable/disable |
| Private key | Authorization ke baad encrypted store |
| Private-key expiry | 30 minute minimum validity |
| Last test | Time, status, message |

### Private-key lifecycle

1. Admin UDIL profile add karta hai.
2. **Test Connection** par MDM `POST /api/authorization_service` ko username/password/code headers bhejta hai.
3. UDIL private key deta hai.
4. MDM private key AES-GCM encrypted save karta hai.
5. Har UDIL command mein `privatekey` aur unique `transactionid` header jata hai.
6. Expiry se pehle private key reuse hota hai.
7. Expiry ke baad MDM auto re-authorize karta hai.
8. Profile URL/password/code change honay par purana private key clear ho jata hai.

### Security

- Password, authentication code aur private key plain text mein save nahi hote.
- Encryption key environment variable `MDM_ENCRYPTION_KEY` se aati hai.
- Production mein encryption key change karke stable rakhna lazmi hai; key badalne se purane encrypted secrets decrypt nahi honge.
- Demo credentials production mein change karna lazmi hai.

---

## 5. Modules and Screens

### 5.1 Login

- Username/password login
- Session cookie, 12-hour expiry
- Role ke according menu hide/show
- Logout
- Demo users: admin, operator, viewer

### 5.2 Dashboard

- Total meters, customers, live meters, active alarms, pending operations, PMTs
- Load trend chart
- Manufacturer-wise aur DDS-type-wise meters
- Recent alarms aur operations
- UDIL profile status badge

### 5.3 Hierarchy

- DISCO → Circle → Division → Subdivision → Grid → Feeder tree
- Hierarchy node create
- Search/filter/export
- Customer/meter/PMT hierarchy assignment

### 5.4 Customers

- Reference number, name, address, phone, email
- Hierarchy, connection type, sanctioned load
- Search, date filter, export CSV/Excel/PDF

### 5.5 Meters

- MSN, global device ID, customer, PMT, hierarchy
- Manufacturer/code, meter type, DDS type, model, phase
- Bidirectional/net-metering flag, SIM, IMEI
- Relay status, live status, last communication
- Single meter creation via UDIL
- Bulk CSV meter creation via UDIL
- Search/filter/export

### 5.6 Operations / DCO-RCO

- Disconnect (relay_operate=0)
- Reconnect (relay_operate=1)
- On-demand data read: INST, BILL, MBIL, LPRO, EVNT
- On-demand parameter read: AUXR, SANC, LSCH, TIOU, IPPO, MDSM, OPPO, WSIM, MSIM, MTST, DMDT, MDI, APMS types
- Meter activate/deactivate
- Reason/office-order note
- Operation history aur status refresh

### 5.7 Parameterization

- Time synchronization
- Meter data sampling / interval
- Optical port activation window
- MDI reset date/time
- IP/port profile
- Wakeup SIM numbers
- TOU calendar
- Major alarms list
- APMS tripping events

### 5.8 Load Management

- Sanctioned load import limit
- Export limit for net-metering meters
- Load shedding schedule slabs
- Requested vs confirmed status

### 5.9 SCO / MCO

- Service Connection Order
- Meter Change Order
- Customer, old meter, new meter, reason
- Pending/completed workflow

### 5.10 PMT / Transformer

- PMT code/name, hierarchy, capacity, installed load
- Meter count, loading percentage
- PMT report/export

### 5.11 Graphs & Analytics

- Daily average/peak load
- Feeder load
- PMT loading
- Alarm categories

### 5.12 Reports & Export

- Billing summary
- Communication status
- Operation summary
- Alarm summary
- Readings search aur date-wise filter
- Export CSV, Excel (.xlsx), PDF
- Export history log

### 5.13 Alarms & Mute

- Event code, category, severity, message
- Acknowledge
- Mute
- Search/date filter/export

### 5.14 Users, Roles & Permissions

Roles:

- `SUPER_ADMIN` — full access
- `OPERATOR` — operations, no user/audit administration, no delete
- `VIEWER` — read/search/export only

Har module ki alag permission:

- Read
- Write/Create
- Update
- Delete
- Search
- Export

Permission matrix screen se change hoti hai. Menu permission ke according hide/show hota hai aur backend API par bhi enforcement hai.

### 5.15 Audit & Logs

Audit trail capture karta hai:

- User
- Action
- Module
- Record ID
- Previous value
- New value
- Reason
- IP address
- Timestamp

System logs operation history dikhate hain: service, MSN, transaction ID, status, status level, request/response.

---

## 6. New Database Design

Shared PostgreSQL database `mdc` mein alag schema `mdm` hai. MDC/UDIL tables schema `mdc` mein rehti hain; MDM un ko disturb nahi karta.

### MDM tables

| Table | Purpose |
|---|---|
| `app_role` | Roles |
| `app_user` | Users, hashed passwords |
| `role_permission` | Module-wise permissions |
| `user_session` | Login sessions |
| `hierarchy_node` | DISCO hierarchy |
| `customer` | Consumers |
| `pmt` | Transformers |
| `meter` | MDM meter registry |
| `udil_profile` | UDIL URL/auth encrypted profile |
| `operation_log` | UDIL commands aur status |
| `sco_mco` | Connection/change orders |
| `alarm` | Alarms/mute |
| `reading_snapshot` | MDM reading snapshots/reports |
| `audit_log` | Audit trail |
| `export_log` | Export history |

### Shared UDIL/MDC tables read

- `mdc.meter_visuals`
- `mdc.instantaneous_data`
- `mdc.billing_data`
- `mdc.monthly_billing_data`
- `mdc.load_profile_data`
- `mdc.events`
- `mdc.device_communication_history`
- `mdc.transaction_status`
- `mdc.meter_command`

UDIL-defined tables ke naam/columns/datatype exact rakhe gaye hain. MDM ki apni tables nayi design se hain.

---

## 7. UDIL Services Used

MDM UDIL 3.3.1 ki 21 services ke contract par kaam karta hai. Main use:

- `authorization_service`
- `device_creation`
- `update_device_metadata`
- `update_meter_status`
- `aux_relay_operations`
- `sanctioned_load_control`
- `load_shedding_scheduling`
- `update_time_of_use`
- `meter_data_sampling`
- `activate_meter_optical_port`
- `update_mdi_reset_date`
- `update_ip_port`
- `update_wake_up_sim_number`
- `update_major_alarms`
- `apms_tripping_events`
- `on_demand_data_read`
- `on_demand_parameter_read`
- `transaction_status`
- `transaction_cancel`
- `parameterization_cancellation`

Meter password change, display-window UDIL service aur wakeup SMS ki UDIL service maujood nahi hai; in ko fake success nahi dikhaya jayega.

---

## 8. Frontend Design

- Modern sidebar, collapsible
- Grouped navigation: Overview, Network, Consumers & Meters, UDIL & Operations, System
- Global search
- Breadcrumbs
- KPI cards aur charts
- Tabs jahan zaroori hon
- Har list screen: search, date from/to, filter, export
- Modal forms
- Status badges
- Responsive layout
- Permission ke according menu/buttons hide/show

---

## 9. Deployment

- Windows: JDK 21 + PostgreSQL + jar + environment variables
- Linux: systemd service
- Container: Docker / Docker Compose
- Kubernetes: Deployment + Service + Secrets
- Database: Flyway migrations auto-run

Detailed documents:

- `docs/DEPLOYMENT-WINDOWS.md`
- `docs/DEPLOYMENT-LINUX.md`
- `docs/DEPLOYMENT-CONTAINER.md`
- `docs/DATABASE.md`

---

## 10. Testing

### Unit tests

- Encryption/decryption
- Password hashing
- CSV/Excel/PDF export generation
- Module completeness

### Live end-to-end test

1. PostgreSQL shared DB start
2. MDC start, meter listener 4059
3. UDIL start
4. Meter Simulator start
5. MDM login
6. UDIL profile test connection
7. Meter creation via UDIL
8. Simulator meter connect
9. DCO/RCO command MDM → UDIL → DB → MDC → simulator
10. Transaction status refresh level 5
11. On-demand read, parameterization, load management
12. Reports/export, roles/permissions, audit

Asal meter lab test aur PITC certification code se bahar external hain.

---

## 11. Current Implementation Status

Is document ke according separate project `~/workspace/mdm-advance/` banaya gaya hai. Paused `~/workspace/mdm` disturb nahi kiya gaya.
