import ApiIcon from '@mui/icons-material/Api';
import BackupIcon from '@mui/icons-material/Backup';
import BlockIcon from '@mui/icons-material/Block';
import BoltIcon from '@mui/icons-material/Bolt';
import CalendarMonthIcon from '@mui/icons-material/CalendarMonth';
import CleaningServicesIcon from '@mui/icons-material/CleaningServices';
import CollectionsBookmarkIcon from '@mui/icons-material/CollectionsBookmark';
import DnsIcon from '@mui/icons-material/Dns';
import DocumentScannerIcon from '@mui/icons-material/DocumentScanner';
import EggIcon from '@mui/icons-material/Egg';
import EnergySavingsLeafIcon from '@mui/icons-material/EnergySavingsLeaf';
import FileUploadIcon from '@mui/icons-material/FileUpload';
import HistoryIcon from '@mui/icons-material/History';
import LinkIcon from '@mui/icons-material/Link';
import LocalDiningIcon from '@mui/icons-material/LocalDining';
import LocalPizzaIcon from '@mui/icons-material/LocalPizza';
import PersonAddIcon from '@mui/icons-material/PersonAdd';
import PersonIcon from '@mui/icons-material/Person';
import PlaylistAddCheckIcon from '@mui/icons-material/PlaylistAddCheck';
import QrCodeScannerIcon from '@mui/icons-material/QrCodeScanner';
import QuestionMarkIcon from '@mui/icons-material/QuestionMark';
import RuleIcon from '@mui/icons-material/Rule';
import GroupsIcon from '@mui/icons-material/Groups';
import ShareIcon from '@mui/icons-material/Share';
import ShoppingCartIcon from '@mui/icons-material/ShoppingCart';
import {ReactNode} from 'react';
import {ApiLevelsScreen} from '../screens/ApiLevelsScreen';
import {AuditLogScreen} from '../screens/AuditLogScreen';
import {BackupsScreen} from '../screens/BackupsScreen';
import {BringExportsScreen} from '../screens/BringExportsScreen';
import {CatalogueScreen} from '../screens/CatalogueScreen';
import {ClassificationScreen} from '../screens/ClassificationScreen';
import {FeaturesScreen} from '../screens/FeaturesScreen';
import {HouseholdsScreen} from '../screens/HouseholdsScreen';
import {ImportsScreen} from '../screens/ImportsScreen';
import {IngredientCleanupScreen} from '../screens/IngredientCleanupScreen';
import {IngredientsScreen} from '../screens/IngredientsScreen';
import {InstanceScreen} from '../screens/InstanceScreen';
import {InvitationsScreen} from '../screens/InvitationsScreen';
import {NameRulesScreen} from '../screens/NameRulesScreen';
import {ScannedProductsScreen} from '../screens/ScannedProductsScreen';
import {ScansScreen} from '../screens/ScansScreen';
import {RecipeCollectionsScreen} from '../screens/RecipeCollectionsScreen';
import {RecipesScreen} from '../screens/RecipesScreen';
import {RelinkScreen} from '../screens/RelinkScreen';
import {SharesScreen} from '../screens/SharesScreen';
import {ShoppingScreen} from '../screens/ShoppingScreen';
import {UnmatchedNamesScreen} from '../screens/UnmatchedNamesScreen';
import {UserCorrectionsScreen} from '../screens/UserCorrectionsScreen';
import {UsersScreen} from '../screens/UsersScreen';
import {WeekplansScreen} from '../screens/WeekplansScreen';

/** Where the api server mounts the panel. Kept in step with `base` in vite.config.ts. */
export const ADMIN_BASE_PATH = '/admin';

export type NavigationGroup = 'Instance' | 'Recipes' | 'Planning & shopping' | 'Ingredients & catalogue';

export interface NavigationItem {
  /** The route under ADMIN_BASE_PATH. */
  route: string;
  label: string;
  icon: ReactNode;
  element: ReactNode;
  group: NavigationGroup;
}

// The one list, in menu order: the router builds its pages from it and the drawer builds its entries.
export const navigationItems: NavigationItem[] = [
  {group: 'Instance', route: 'instance', label: 'Instance', icon: <DnsIcon />, element: <InstanceScreen />},
  {group: 'Instance', route: 'users', label: 'Users', icon: <PersonIcon />, element: <UsersScreen />},
  {group: 'Instance', route: 'invitations', label: 'Invitations', icon: <PersonAddIcon />,
    element: <InvitationsScreen />},
  {group: 'Instance', route: 'households', label: 'Households', icon: <GroupsIcon />, element: <HouseholdsScreen />},
  {group: 'Instance', route: 'features', label: 'Features', icon: <BoltIcon />, element: <FeaturesScreen />},
  {group: 'Instance', route: 'backups', label: 'Backups', icon: <BackupIcon />, element: <BackupsScreen />},
  {group: 'Instance', route: 'api-levels', label: 'API levels', icon: <ApiIcon />, element: <ApiLevelsScreen />},
  {group: 'Instance', route: 'audit-log', label: 'Audit log', icon: <HistoryIcon />, element: <AuditLogScreen />},
  {group: 'Recipes', route: 'recipes', label: 'Recipes', icon: <LocalDiningIcon />, element: <RecipesScreen />},
  {group: 'Recipes', route: 'collections', label: 'Collections', icon: <CollectionsBookmarkIcon />,
    element: <RecipeCollectionsScreen />},
  {group: 'Recipes', route: 'imports', label: 'Imports', icon: <LinkIcon />, element: <ImportsScreen />},
  {group: 'Recipes', route: 'scans', label: 'Scans', icon: <DocumentScannerIcon />,
    element: <ScansScreen />},
  {group: 'Recipes', route: 'shares', label: 'Shared recipes', icon: <ShareIcon />, element: <SharesScreen />},
  {group: 'Planning & shopping', route: 'weekplans', label: 'Weekplans', icon: <CalendarMonthIcon />,
    element: <WeekplansScreen />},
  {group: 'Planning & shopping', route: 'shopping', label: 'Shopping lists', icon: <ShoppingCartIcon />,
    element: <ShoppingScreen />},
  {group: 'Planning & shopping', route: 'bringexports', label: 'Bring exports', icon: <FileUploadIcon />,
    element: <BringExportsScreen />},
  {group: 'Ingredients & catalogue', route: 'ingredients', label: 'Ingredients', icon: <LocalPizzaIcon />,
    element: <IngredientsScreen />},
  {group: 'Ingredients & catalogue', route: 'ingredient-cleanup', label: 'Ingredient cleanup',
    icon: <CleaningServicesIcon />, element: <IngredientCleanupScreen />},
  {group: 'Ingredients & catalogue', route: 'catalogue', label: 'Nutrition catalogue', icon: <EggIcon />,
    element: <CatalogueScreen />},
  {group: 'Ingredients & catalogue', route: 'scanned-products', label: 'Scanned products',
    icon: <QrCodeScannerIcon />, element: <ScannedProductsScreen />},
  {group: 'Ingredients & catalogue', route: 'relinking', label: 'Relinking', icon: <PlaylistAddCheckIcon />,
    element: <RelinkScreen />},
  {group: 'Ingredients & catalogue', route: 'diet-classification', label: 'Diet classification',
    icon: <EnergySavingsLeafIcon />, element: <ClassificationScreen />},
  {group: 'Ingredients & catalogue', route: 'unmatched-names', label: 'Unmatched names',
    icon: <QuestionMarkIcon />, element: <UnmatchedNamesScreen />},
  {group: 'Ingredients & catalogue', route: 'user-corrections', label: 'User corrections', icon: <RuleIcon />,
    element: <UserCorrectionsScreen />},
  {group: 'Ingredients & catalogue', route: 'name-rules', label: 'Name rules', icon: <BlockIcon />,
    element: <NameRulesScreen />},
];

export const pathOf = (item: NavigationItem) => ADMIN_BASE_PATH + '/' + item.route;
