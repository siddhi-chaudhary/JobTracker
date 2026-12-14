#!/usr/bin/env python3
"""Generates JPA entities, Spring Data repositories and the Flyway V1 migration from one schema spec,
so Java model and SQL cannot drift apart. Run from project root: python3 tools/gen.py"""
import re, os
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PKG = "com.jobtracker"
def snake(n): return re.sub(r'([A-Z])', lambda m: '_' + m.group(1).lower(), n)
S = lambda l=255, **k: ('String', dict(len=l, **k))
T = lambda **k: ('String', dict(text=True, **k))
B = lambda **k: ('Boolean', dict(nullable=False, default='false', **k))
def L(**k): return ('Long', k)
def I(**k): return ('Integer', k)
D = lambda **k: ('LocalDate', k)
TM = lambda **k: ('LocalTime', k)
INS = lambda **k: ('Instant', k)
NOW = lambda: ('Instant', dict(nullable=False, default='Instant.now()'))
def EN(e, **k): return (e, dict(enum=True, **k))
UID = ('Long', dict(nullable=False, fk=('users', 'CASCADE')))

ENUMS = {
 'UserStatus': 'PENDING ACTIVE',
 'AppStatus': 'SAVED APPLIED ASSESSMENT INTERVIEW AWAITING_RESPONSE REJECTED OFFER_RECEIVED OFFER_ACCEPTED OFFER_DECLINED WITHDRAWN',
 'InterviewStatus': 'SCHEDULED COMPLETED RESCHEDULED CANCELLED',
 'InterviewOutcome': 'AWAITING_RESULT PASSED FAILED',
 'EmailEventType': 'APPLICATION_CONFIRMATION ASSESSMENT_INVITATION INTERVIEW_INVITATION INTERVIEW_RESCHEDULE INTERVIEW_CANCELLATION INTERVIEW_RESULT REJECTION OFFER OFFER_ACCEPTANCE OFFER_DECLINE ADDITIONAL_INFO_REQUEST OTHER_JOB_RELATED NOT_JOB_RELATED',
 'ReviewStatus': 'NEEDS_REVIEW CORRECTED CONFIRMED REJECTED IGNORED',
 'GmailStatus': 'CONNECTED DISCONNECTED REVOKED ERROR',
}

ENT = {
 'User': dict(table='users', fields=[
   ('email', S(255, nullable=False, unique=True)),
   ('passwordHash', S(100, nullable=False, json_ignore=True)),
   ('fullName', S(120, nullable=False)),
   ('phone', S(30)), ('headline', S(160)), ('location', S(120)),
   ('status', EN('UserStatus', nullable=False, default='UserStatus.PENDING')),
   ('mfaEnabled', B(json_ignore=True)),
   ('mfaSecretEnc', S(500, json_ignore=True)),
   ('createdAt', NOW()), ('lastLoginAt', INS())], repo=['Optional<User> findByEmailIgnoreCase(String email);']),
 'UserPreferences': dict(table='user_preferences', fields=[
   ('userId', ('Long', dict(nullable=False, unique=True, fk=('users', 'CASCADE')))),
   ('timezone', S(64, nullable=False, default='"UTC"')),
   ('preferredRoles', S(500)), ('preferredLocations', S(500)), ('preferredJobTypes', S(255)),
   ('experienceLevel', S(40)),
   ('notifyInterviewReminders', ('Boolean', dict(nullable=False, default='true'))),
   ('notifyEmailDetections', ('Boolean', dict(nullable=False, default='true'))),
   ('defaultRangeDays', ('Integer', dict(nullable=False, default='0'))),
   ('onboardingCompleted', B())],
   repo=['Optional<UserPreferences> findByUserId(Long userId);']),
 'RecoveryCode': dict(table='recovery_codes', fields=[
   ('userId', UID), ('codeHash', S(100, nullable=False, json_ignore=True)), ('used', B()), ('createdAt', NOW())],
   repo=['List<RecoveryCode> findByUserIdAndUsedFalse(Long userId);', 'long countByUserIdAndUsedFalse(Long userId);', '@Transactional void deleteByUserId(Long userId);']),
 'VerificationCode': dict(table='email_verification_codes', fields=[
   ('userId', UID), ('purpose', S(30, nullable=False)), ('newEmail', S(255)),
   ('codeHash', S(100, nullable=False)), ('expiresAt', INS(nullable=False)),
   ('attempts', ('Integer', dict(nullable=False, default='0'))), ('used', B()),
   ('lastSentAt', NOW()), ('createdAt', NOW())],
   repo=['Optional<VerificationCode> findFirstByUserIdAndPurposeAndUsedFalseOrderByIdDesc(Long userId, String purpose);']),
 'PasswordResetToken': dict(table='password_reset_tokens', fields=[
   ('userId', UID), ('tokenHash', S(64, nullable=False, unique=True)), ('expiresAt', INS(nullable=False)),
   ('used', B()), ('createdAt', NOW())],
   repo=['Optional<PasswordResetToken> findByTokenHash(String tokenHash);']),
 'JobApplication': dict(table='job_applications', fields=[
   ('userId', UID), ('company', S(200, nullable=False)), ('role', S(200, nullable=False)),
   ('applicationDate', D()), ('jobLink', S(1000)),
   ('status', EN('AppStatus', nullable=False, default='AppStatus.APPLIED')),
   ('location', S(200)), ('jobType', S(40)), ('source', S(80)), ('salary', S(60)), ('currency', S(10)),
   ('jobDescription', T()), ('notes', T()), ('followUpDate', D()),
   ('offerDetails', T()), ('offerDeadline', D()), ('tags', S(255)),
   ('archived', B()), ('createdAt', NOW()), ('updatedAt', NOW())],
   touch='updatedAt',
   indexes=[('idx_app_user_status', 'user_id, status'), ('idx_app_user_company', 'user_id, company, role')],
   repo=['Optional<JobApplication> findByIdAndUserId(Long id, Long userId);',
         'List<JobApplication> findByUserIdAndArchivedFalse(Long userId);'], spec=True),
 'ApplicationEvent': dict(table='application_events', fields=[
   ('userId', UID), ('applicationId', ('Long', dict(nullable=False, fk=('job_applications', 'CASCADE')))),
   ('eventType', S(40, nullable=False)), ('title', S(200, nullable=False)), ('description', S(1000)),
   ('detectionId', ('Long', dict(fk=('email_detections', 'SET NULL')))),
   ('occurredAt', NOW()), ('createdAt', NOW())],
   indexes=[('idx_evt_app', 'application_id, occurred_at')],
   repo=['List<ApplicationEvent> findByApplicationIdAndUserIdOrderByOccurredAtDesc(Long applicationId, Long userId);',
         'List<ApplicationEvent> findTop15ByUserIdOrderByOccurredAtDesc(Long userId);',
         'boolean existsByDetectionIdAndEventType(Long detectionId, String eventType);']),
 'Interview': dict(table='interviews', fields=[
   ('userId', UID), ('applicationId', ('Long', dict(nullable=False, fk=('job_applications', 'CASCADE')))),
   ('roundName', S(100)), ('interviewDate', D(nullable=False)), ('interviewTime', TM(nullable=False)),
   ('timezone', S(64, nullable=False)), ('startsAt', INS(nullable=False)),
   ('mode', S(20)), ('meetingLink', S(1000)), ('location', S(255)),
   ('status', EN('InterviewStatus', nullable=False, default='InterviewStatus.SCHEDULED')),
   ('outcome', EN('InterviewOutcome', nullable=False, default='InterviewOutcome.AWAITING_RESULT')),
   ('notes', T()), ('sourceDetectionId', ('Long', dict(fk=('email_detections', 'SET NULL')))),
   ('reminderSent', B()), ('createdAt', NOW()), ('updatedAt', NOW())],
   touch='updatedAt', indexes=[('idx_int_user_start', 'user_id, starts_at')],
   repo=['Optional<Interview> findByIdAndUserId(Long id, Long userId);',
         'List<Interview> findByUserIdOrderByStartsAtAsc(Long userId);',
         'List<Interview> findByApplicationIdAndUserIdOrderByStartsAtAsc(Long applicationId, Long userId);',
         'List<Interview> findByStatusAndReminderSentFalseAndStartsAtBetween(InterviewStatus status, Instant from, Instant to);']),
 'ImportedEmail': dict(table='imported_emails', fields=[
   ('userId', UID), ('gmailMessageId', S(64, nullable=False)), ('threadId', S(64)),
   ('subject', S(500)), ('sender', S(320)), ('receivedAt', INS()), ('excerpt', T()), ('createdAt', NOW())],
   unique=[('uq_email_msg', 'user_id, gmail_message_id')],
   repo=['boolean existsByUserIdAndGmailMessageId(Long userId, String gmailMessageId);',
         'Optional<ImportedEmail> findByIdAndUserId(Long id, Long userId);',
         '@Transactional void deleteByUserId(Long userId);']),
 'EmailDetection': dict(table='email_detections', fields=[
   ('userId', UID), ('importedEmailId', ('Long', dict(nullable=False, unique=True, fk=('imported_emails', 'CASCADE')))),
   ('jobRelated', ('Boolean', dict(nullable=False, default='true'))),
   ('eventType', EN('EmailEventType', nullable=False, default='EmailEventType.OTHER_JOB_RELATED')),
   ('company', S(200)), ('role', S(200)), ('applicationDate', D()),
   ('interviewDate', D()), ('interviewTime', TM()), ('timezone', S(64)), ('roundName', S(100)),
   ('mode', S(20)), ('meetingLink', S(1000)), ('location', S(255)), ('offerInfo', T()),
   ('responseDeadline', D()), ('followUpDate', D()), ('interviewOutcome', EN('InterviewOutcome')),
   ('confidence', ('Double', dict(nullable=False, default='0.0'))), ('classifier', S(40)),
   ('status', EN('ReviewStatus', nullable=False, default='ReviewStatus.NEEDS_REVIEW')),
   ('linkedApplicationId', ('Long', dict(fk=('job_applications', 'SET NULL')))),
   ('createdAt', NOW()), ('reviewedAt', INS())],
   indexes=[('idx_det_user_status', 'user_id, status')],
   repo=['Optional<EmailDetection> findByIdAndUserId(Long id, Long userId);',
         'Optional<EmailDetection> findByImportedEmailId(Long importedEmailId);',
         'List<EmailDetection> findByUserIdOrderByCreatedAtDesc(Long userId);',
         'List<EmailDetection> findByLinkedApplicationIdAndUserId(Long applicationId, Long userId);']),
 'CalendarEvent': dict(table='calendar_events', fields=[
   ('userId', UID), ('type', S(20, nullable=False)), ('title', S(255, nullable=False)), ('description', S(1000)),
   ('startsAt', INS(nullable=False)), ('endsAt', INS()), ('allDay', B()), ('eventDate', D()), ('timezone', S(64)),
   ('applicationId', ('Long', dict(fk=('job_applications', 'CASCADE')))),
   ('interviewId', ('Long', dict(unique=True, fk=('interviews', 'CASCADE')))),
   ('status', S(20, nullable=False, default='"ACTIVE"')),
   ('createdAt', NOW()), ('updatedAt', NOW())],
   touch='updatedAt', indexes=[('idx_cal_user_start', 'user_id, starts_at')],
   repo=['Optional<CalendarEvent> findByIdAndUserId(Long id, Long userId);',
         'Optional<CalendarEvent> findByInterviewId(Long interviewId);',
         'List<CalendarEvent> findByApplicationIdAndUserIdOrderByStartsAtAsc(Long applicationId, Long userId);',
         'Optional<CalendarEvent> findFirstByApplicationIdAndTypeAndStatus(Long applicationId, String type, String status);',
         'List<CalendarEvent> findByUserIdAndStatusAndStartsAtBetweenOrderByStartsAtAsc(Long userId, String status, Instant from, Instant to);']),
 'GmailIntegration': dict(table='gmail_integrations', fields=[
   ('userId', ('Long', dict(nullable=False, unique=True, fk=('users', 'CASCADE')))),
   ('googleEmail', S(320)), ('refreshTokenEnc', S(1000, json_ignore=True)),
   ('status', EN('GmailStatus', nullable=False, default='GmailStatus.DISCONNECTED')),
   ('scope', S(500)), ('connectedAt', INS()), ('lastSyncAt', INS()),
   ('lastSyncStatus', S(40)), ('lastSyncMessage', S(500))],
   repo=['Optional<GmailIntegration> findByUserId(Long userId);', 'List<GmailIntegration> findByStatus(GmailStatus status);']),
 'GmailSyncRun': dict(table='gmail_sync_runs', fields=[
   ('userId', UID), ('startedAt', NOW()), ('finishedAt', INS()), ('status', S(20)),
   ('fetched', ('Integer', dict(nullable=False, default='0'))), ('newDetections', ('Integer', dict(nullable=False, default='0'))),
   ('message', S(500))],
   repo=['List<GmailSyncRun> findTop10ByUserIdOrderByIdDesc(Long userId);']),
}

JT = {'String':'String','Long':'Long','Integer':'Integer','Boolean':'Boolean','Double':'Double',
      'LocalDate':'LocalDate','LocalTime':'LocalTime','Instant':'Instant'}
ST = {'String':None,'Long':'BIGINT','Integer':'INT','Boolean':'BOOLEAN','Double':'DOUBLE',
      'LocalDate':'DATE','LocalTime':'TIME','Instant':'DATETIME(6)'}

def gen():
    jd = os.path.join(ROOT, 'src/main/java/com/jobtracker')
    for e, vals in ENUMS.items():
        open(f'{jd}/domain/{e}.java', 'w').write(f"package {PKG}.domain;\n\npublic enum {e} {{ {', '.join(vals.split())} }}\n")
    fk_sql = []
    sql = ["-- GENERATED by tools/gen.py from the schema spec. Edit the spec, not this file, until the first release.\n"]
    for cls, d in ENT.items():
        imps = {'jakarta.persistence.*', 'lombok.Getter', 'lombok.Setter', 'lombok.NoArgsConstructor'}
        body, cols, fks = [], ["id BIGINT AUTO_INCREMENT PRIMARY KEY"], []
        for name, (typ, o) in d['fields']:
            col = snake(name); nn = o.get('nullable', True) is False
            ann = []
            if typ in ('LocalDate', 'LocalTime', 'Instant'): imps.add('java.time.' + typ)
            if o.get('json_ignore'): imps.add('com.fasterxml.jackson.annotation.JsonIgnore'); ann.append('@JsonIgnore')
            if o.get('enum'):
                ann.append('@Enumerated(EnumType.STRING)')
                ann.append(f'@Column(name="{col}", length=40, nullable={str(not nn).lower()})')
                sqlt = 'VARCHAR(40)'
            elif o.get('text'):
                ann.append(f'@Column(name="{col}", columnDefinition="TEXT")'); sqlt = 'TEXT'
            elif typ == 'String':
                ann.append(f'@Column(name="{col}", length={o["len"]}, nullable={str(not nn).lower()})'); sqlt = f'VARCHAR({o["len"]})'
            else:
                ann.append(f'@Column(name="{col}", nullable={str(not nn).lower()})'); sqlt = ST[typ]
            jt = 'boolean' if typ == 'Boolean' else typ
            init = f' = {o["default"]}' if 'default' in o else ''
            body.append('    ' + ' '.join(ann) + f'\n    private {jt} {name}{init};')
            c = f'{col} {sqlt}'
            if nn: c += ' NOT NULL'
            if 'default' in o and typ in ('Boolean', 'Integer', 'Double'): c += f' DEFAULT {o["default"]}'
            if 'default' in o and typ == 'String': c += f" DEFAULT {o['default'].replace(chr(34), chr(39))}"
            if o.get('unique'): c += ' UNIQUE'
            cols.append(c)
            if 'fk' in o: fk_sql.append(f'ALTER TABLE {d["table"]} ADD CONSTRAINT fk_{d["table"]}_{col} FOREIGN KEY ({col}) REFERENCES {o["fk"][0]}(id) ON DELETE {o["fk"][1]};')
        for n, c in d.get('unique', []): cols.append(f'CONSTRAINT {n} UNIQUE ({c})')
        sql.append(f'CREATE TABLE {d["table"]} (\n  ' + ',\n  '.join(cols + fks) + '\n);')
        for n, c in d.get('indexes', []): sql.append(f'CREATE INDEX {n} ON {d["table"]} ({c});')
        sql.append('')
        touch = ''
        if d.get('touch'):
            touch = f'\n    @PrePersist @PreUpdate\n    void touch() {{ this.{d["touch"]} = Instant.now(); }}\n'
        src = f"package {PKG}.domain;\n\n" + ''.join(f'import {i};\n' for i in sorted(imps)) + \
              f'\n@Entity\n@Table(name = "{d["table"]}")\n@Getter @Setter @NoArgsConstructor\npublic class {cls} {{\n' \
              f'    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)\n    private Long id;\n\n' + '\n\n'.join(body) + '\n' + touch + '}\n'
        open(f'{jd}/domain/{cls}.java', 'w').write(src)
        rimps = ['java.time.Instant', 'java.util.*', 'org.springframework.data.jpa.repository.JpaRepository', f'{PKG}.domain.*', 'org.springframework.transaction.annotation.Transactional']
        ex = 'JpaRepository<%s, Long>' % cls
        if d.get('spec'):
            rimps.append('org.springframework.data.jpa.repository.JpaSpecificationExecutor'); ex += f', JpaSpecificationExecutor<{cls}>'
        rsrc = f"package {PKG}.repository;\n\n" + ''.join(f'import {i};\n' for i in rimps) + \
               f'\npublic interface {cls}Repository extends {ex} {{\n' + ''.join(f'    {m}\n' for m in d.get('repo', [])) + '}\n'
        open(f'{jd}/repository/{cls}Repository.java', 'w').write(rsrc)
    sql.append('-- Foreign keys are added last so table creation order never matters')
    sql.extend(fk_sql)
    open(os.path.join(ROOT, 'src/main/resources/db/migration/V1__init.sql'), 'w').write('\n'.join(sql) + '\n')
    # Mermaid ER diagram from the same spec
    mt = {'String':'string','Long':'bigint','Integer':'int','Boolean':'boolean','Double':'double','LocalDate':'date','LocalTime':'time','Instant':'datetime'}
    er = ['# ER diagram (generated from tools/gen.py)\n', '```mermaid', 'erDiagram']
    for cls, d in ENT.items():
        er.append(f'  {d["table"]} {{')
        er.append('    bigint id PK')
        for name, (typ, o) in d['fields']:
            tag = ' FK' if 'fk' in o else (' UK' if o.get('unique') else '')
            er.append(f'    {"string" if o.get("enum") else mt[typ]} {snake(name)}{tag}')
        er.append('  }')
    for cls, d in ENT.items():
        for name, (typ, o) in d['fields']:
            if 'fk' in o:
                card = '|o--o|' if o.get('unique') else '}o--||' if o['fk'][1] == 'CASCADE' and not o.get('nullable', True) is False else '}o--o|'
                if o.get('unique'): card = '|o--||' if o.get('nullable', True) is False else '|o--o|'
                else: card = '}o--||' if o.get('nullable', True) is False else '}o--o|'
                er.append(f'  {o["fk"][0]} {card} {d["table"]} : "{snake(name)} ({o["fk"][1].lower().replace(" ","_")})"')
    er.append('```')
    os.makedirs(os.path.join(ROOT, 'docs'), exist_ok=True)
    open(os.path.join(ROOT, 'docs/ER_DIAGRAM.md'), 'w').write('\n'.join(er) + '\n')
gen()
print('generated')
