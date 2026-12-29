import CheckIcon from '@mui/icons-material/Check';
import CloseIcon from '@mui/icons-material/Close';
import {Alert, Box, Chip, LinearProgress, Stack, Typography} from '@mui/material';
import {ReactNode} from 'react';
import {InstanceOverview as Overview} from '../../api';
import {Panel} from './Panel';

const Section = (props: {title: string, children: ReactNode}) => (
  <Panel title={props.title}>
    <Stack spacing={0.75} sx={{mt: 0.5}}>{props.children}</Stack>
  </Panel>
);

const Row = (props: {label: string, children: ReactNode}) => (
  <Box sx={{display: 'flex', flexWrap: 'wrap', columnGap: 2, alignItems: 'center'}}>
    <Typography variant="body2" color="text.secondary" sx={{width: 170, flexShrink: 0}}>
      {props.label}
    </Typography>
    <Typography variant="body2" component="div" sx={{minWidth: 0, overflowWrap: 'anywhere'}}>
      {props.children}
    </Typography>
  </Box>
);

const Flag = (props: {label: string, on: boolean, note?: string}) => (
  <Chip
    size="small"
    color={props.on ? 'success' : 'default'}
    icon={props.on ? <CheckIcon /> : <CloseIcon />}
    label={props.label + (props.note ? ' (' + props.note + ')' : '')}
  />
);

const missingMailSettings = (overview: Overview) => {
  const missing = [
    overview.mail.from ? undefined : 'MAIL_FROM',
    overview.instanceUrl.configured ? undefined : 'INSTANCE_URL',
  ].filter(Boolean);
  return missing.join(' and ') + (missing.length > 1 ? ' are' : ' is') + ' missing';
};

const orNotSet = (value: string | number | null) => value ?? 'Not set';

// What the instance runs with, as the server reports it. Only the server decides what is safe to show.
export const InstanceOverview = (props: {overview?: Overview, loading: boolean, error?: string}) => {
  const {overview} = props;
  return (
    <Stack spacing={1.5}>
      {props.error && <Alert severity="error">{props.error}</Alert>}
      {props.loading && <LinearProgress />}
      {overview && (
        <>
          <Section title="Instance">
            <Row label="Version">{orNotSet(overview.version)}</Row>
            <Row label="API level">{overview.apiLevel}</Row>
            <Row label="Address">{overview.instanceUrl.effective}</Row>
            {!overview.instanceUrl.configured && (
              <Alert severity="warning">
                INSTANCE_URL is not set; links are built from the address you opened the panel with.
                Set it so links work for everyone.
              </Alert>
            )}
          </Section>

          <Section title="Mail">
            {overview.mail.configured ? (
              <>
                <Row label="Server">
                  {overview.mail.host}:{overview.mail.port} ({overview.mail.protocol}
                  {overview.mail.startTls ? ', STARTTLS' : ''})
                </Row>
                <Row label="Sender">{orNotSet(overview.mail.from)}</Row>
              </>
            ) : (
              <Row label="Server">
                Not configured. Invitation and password reset links are handed over by hand.
              </Row>
            )}
            {overview.mail.configured && !overview.mail.enabled && (
              <Alert severity="warning">
                SMTP is set, but {missingMailSettings(overview)}, so no mail is sent.
              </Alert>
            )}
            <Row label="Open signups">
              {overview.registration.confirmation === 'MAIL' ?
                'Confirmed through the link in an email' : 'Wait until an administrator activates them'}
            </Row>
          </Section>

          <Section title="Features">
            <Stack direction="row" useFlexGap sx={{flexWrap: 'wrap', gap: 1}}>
              <Flag label="Sharing" on={overview.features.sharing} />
              <Flag label="Households" on={overview.features.households} />
              <Flag label="API keys" on={overview.features.apiKeys} />
              <Flag
                label="Recipe scan"
                on={overview.features.recipeScan.enabled}
                note={overview.features.recipeScan.configured ? undefined : 'not configured'}
              />
              <Flag
                label="Ingredient scan"
                on={overview.features.ingredientScan.enabled}
                note={overview.features.ingredientScan.configured ? undefined : 'not configured'}
              />
              <Flag
                label="Package scan"
                on={overview.features.packageScan.enabled}
                note={overview.features.packageScan.configured ? undefined : 'not configured'}
              />
              <Flag label="Public kitchen tools" on={overview.features.publicTools} />
            </Stack>
          </Section>

          <Section title="Live updates">
            {overview.liveUpdates.enabled ? (
              <>
                <Row label="Open connections">{overview.liveUpdates.connections}</Row>
                <Row label="People connected">{overview.liveUpdates.people}</Row>
                <Row label="Lists listened to">{overview.liveUpdates.lists}</Row>
              </>
            ) : (
              <Row label="Status">Off. Apps see list changes when they next sync.</Row>
            )}
            <Row label="Limit">
              {overview.liveUpdates.maxConnections.toLocaleString()} connections at once, shared with ordinary
              requests; a reverse proxy in front may stop earlier
            </Row>
          </Section>

          <Section title="Sign in with Google">
            {overview.googleSignIn ? (
              <>
                <Row label="Web app">{overview.googleSignIn.clientId}</Row>
                <Row label="Android app">
                  {overview.googleSignIn.androidClientId ?? 'Not set. The Android app doesn\'t offer Google.'}
                </Row>
              </>
            ) : (
              <Row label="Status">Off. Set GOOGLE_CLIENT_ID to offer it.</Row>
            )}
          </Section>

          <Section title="Open Food Facts">
            {overview.openFoodFacts.exported ? (
              <>
                <Row label="Data of">{overview.openFoodFacts.exported}</Row>
                <Row label="Products">{overview.openFoodFacts.products?.toLocaleString()}</Row>
              </>
            ) : (
              <Row label="Status">
                {overview.openFoodFacts.enabled ?
                  'On, but no data yet. The server downloads it in the background and tries again when that fails.' :
                  'Off. Set OPEN_FOOD_FACTS_ENABLED to offer its products in the food diary.'}
              </Row>
            )}
          </Section>

          <Section title="Data retention">
            {overview.retention.inactiveAccountMonths > 0 ? (
              <>
                <Row label="Deleted after">
                  {overview.retention.inactiveAccountMonths} months without a sign in or any use
                </Row>
                <Row label="Kept">Administrators and demo accounts</Row>
                <Row label="Notices">
                  {overview.mail.enabled ?
                    'Emailed 14 and 7 days before; locked and unconfirmed accounts get none' :
                    'None, as this instance can\'t send email, so only locked and unconfirmed accounts are deleted'}
                </Row>
              </>
            ) : (
              <Row label="Status">Off. Set DATA_RETENTION_INACTIVE_MONTHS to delete unused accounts.</Row>
            )}
          </Section>

          <Section title="Services">
            <Row label="Recipe import">{orNotSet(overview.services.recipeImportUrl)}</Row>
            <Row label="Scans">{orNotSet(overview.services.scanServiceUrl)}</Row>
          </Section>

          <Section title="Legal documents">
            <Row label="Directory">{overview.legal.directory}</Row>
            <Stack direction="row" useFlexGap sx={{flexWrap: 'wrap', gap: 1}}>
              {overview.legal.documents.map((entry) => (
                <Flag
                  key={entry.document}
                  label={entry.document}
                  on={entry.published}
                  note={entry.published ? undefined : 'missing'}
                />
              ))}
            </Stack>
          </Section>

          <Section title="Limits">
            <Row label="Upload">{overview.limits.maxUploadMb} MB</Row>
            <Row label="Image">{overview.limits.maxImageMb} MB</Row>
          </Section>
        </>
      )}
    </Stack>
  );
};
