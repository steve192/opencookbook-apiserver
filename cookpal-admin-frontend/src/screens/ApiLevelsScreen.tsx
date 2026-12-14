import {Box, Stack, TextField} from '@mui/material';
import {PieChart} from '@mui/x-charts/PieChart';
import {useCallback, useState} from 'react';
import {ApiLevels, ApiLevelsApi} from '../api';
import {Overview} from '../components/Overview';
import {percentOf, shareOf} from '../components/percent';
import {StatPanel} from '../components/StatPanel';
import {StatTiles} from '../components/StatTiles';
import {useAsyncData} from '../hooks/useAsyncData';
import {useDebounced} from '../hooks/useDebounced';

const DEFAULT_DAYS = 30;

const daysOf = (typed: string) => /^\d+$/.test(typed) && Number(typed) >= 1 ? Number(typed) : undefined;

const signInsOf = (inUse: ApiLevels['inUse'], counted: (level: number | null) => boolean) =>
  inUse.filter((entry) => counted(entry.level)).reduce((sum, entry) => sum + entry.signIns, 0);

const labelOf = (level: number | null, server: ApiLevels['server']) => {
  if (level === null) {
    return 'No level sent';
  }
  if (level < server.minClientLevel) {
    return `Level ${level}, no longer served`;
  }
  return level === server.level ? `Level ${level}, this server's` : `Level ${level}`;
};

/** How fast apps follow a new API level: sign ins by the level their app sent last. */
export const ApiLevelsScreen = () => {
  const [typedDays, setTypedDays] = useState(String(DEFAULT_DAYS));
  const [days, setDays] = useState(DEFAULT_DAYS);
  const debouncedDays = useDebounced(days);
  const load = useCallback(() => ApiLevelsApi.inUse(debouncedDays), [debouncedDays]);
  const levels = useAsyncData<ApiLevels | undefined>(load, undefined);
  const typedValid = daysOf(typedDays) !== undefined;

  const type = (typed: string) => {
    setTypedDays(typed);
    const valid = daysOf(typed);
    if (valid !== undefined) {
      setDays(valid);
    }
  };

  return (
    <Box sx={{overflow: 'auto', minHeight: 0}}>
      <Stack spacing={1.5} sx={{pt: 1}}>
        <TextField size="small" type="number" label="Used in the last days" value={typedDays} sx={{width: 200}}
          error={!typedValid} helperText={typedValid ? undefined : 'A whole number of days, at least 1'}
          slotProps={{htmlInput: {min: 1}}} onChange={(event) => type(event.target.value)} />
        <Overview data={levels}>
          {({server, inUse}) => {
            const signIns = signInsOf(inUse, () => true);
            const apps = signInsOf(inUse, (level) => level !== null);
            const behind = signInsOf(inUse, (level) => level !== null && level < server.level);
            return (
              <>
                <StatTiles title={`Sign ins used in the last ${debouncedDays} days`} stats={[
                  {label: 'Sign ins', value: signIns, hint: 'One per sign in, the admin panel included'},
                  {label: 'Apps behind this server', value: behind, hint: shareOf(behind, apps, 'apps sending a level')},
                ]} />
                <StatPanel title="Sign ins by API level" empty={signIns === 0}
                  hint="By the level the app sent last. No level: apps from before API levels and the admin panel.">
                  <PieChart height={320} sx={{mt: 1}}
                    slotProps={{legend: {direction: 'vertical', position: {vertical: 'bottom', horizontal: 'center'}}}}
                    series={[{
                      data: inUse.map((entry) => ({
                        id: String(entry.level),
                        value: entry.signIns,
                        label: `${labelOf(entry.level, server)}: ${entry.signIns}`,
                      })),
                      arcLabel: (item) => percentOf(item.value, signIns),
                      arcLabelMinAngle: 35,
                    }]} />
                </StatPanel>
              </>
            );
          }}
        </Overview>
      </Stack>
    </Box>
  );
};
