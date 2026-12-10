import {Box, Tab, Tabs} from '@mui/material';
import {ReactNode} from 'react';
import {useSearchParams} from 'react-router-dom';

export interface ScreenTab {
  /** Its value of ?tab=, so a tab can be linked to and survives a reload. */
  key: string;
  label: string;
  element: ReactNode;
}

export const TabbedScreen = (props: {tabs: ScreenTab[]}) => {
  const [params, setParams] = useSearchParams();
  const current = props.tabs.find((tab) => tab.key === params.get('tab')) ?? props.tabs[0];

  return (
    <Box sx={{display: 'flex', flexDirection: 'column', height: {md: '100%'}, minHeight: 0}}>
      <Tabs
        value={current.key}
        onChange={(_event, key: string) => setParams({tab: key}, {replace: true})}
        variant="scrollable"
        allowScrollButtonsMobile
        sx={{mb: 2, borderBottom: 1, borderColor: 'divider', flexShrink: 0}}
      >
        {props.tabs.map((tab) => <Tab key={tab.key} value={tab.key} label={tab.label} />)}
      </Tabs>
      <Box sx={{flexGrow: 1, minHeight: 0, display: 'flex', flexDirection: 'column', overflow: {md: 'auto'}}}>
        {current.element}
      </Box>
    </Box>
  );
};
