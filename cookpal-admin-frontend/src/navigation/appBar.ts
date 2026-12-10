import {Theme, useScrollTrigger} from '@mui/material';
import {CSSProperties} from 'react';

type ToolbarStyle = {[key: string]: ToolbarStyle | CSSProperties[keyof CSSProperties]};

const asTop = (style: ToolbarStyle): ToolbarStyle => Object.fromEntries(Object.entries(style).map(([key, value]) =>
  key === 'minHeight' ? ['top', value] : [key, typeof value === 'object' ? asTop(value as ToolbarStyle) : value]));

/** Where whatever sticks below the app bar sits: the app bar's height, as MUI's toolbar sets it per screen. */
export const belowAppBar = (theme: Theme) => asTop(theme.mixins.toolbar as ToolbarStyle);

/** Below md the page scrolls as a whole and the app bar slides away while it scrolls down. */
export const useAppBarHidden = () => useScrollTrigger();
