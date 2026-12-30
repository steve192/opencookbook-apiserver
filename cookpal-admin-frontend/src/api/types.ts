export type Role = 'ADMIN' | 'DEMO';

export interface UserAccount {
  userId: number;
  emailAddress: string;
  activated: boolean;
  roles: Role | null;
  createdOn: string;
  lastChange: string;
}

export type SignInMethod = 'PASSWORD' | 'GOOGLE';

/** A row of the account list, which is the only place activity and counts are reported. */
export interface User extends UserAccount {
  /** Null when not used since signing up. */
  lastActiveAt: string | null;
  /** Null when not signed in since this was recorded. */
  lastSignInAt: string | null;
  signInMethods: SignInMethod[];
  recipeCount: number;
  ingredientCount: number;
}

export interface UserUpdate {
  emailAddress: string;
  activated: boolean;
  role: Role | null;
}

export type RecipeType = 'VEGAN' | 'VEGETARIAN' | 'MEAT';

export interface Recipe {
  id: number;
  title: string;
  ownerUserId: number | null;
  ownerEmailAddress: string | null;
  servings: number;
  preparationTime: number | null;
  totalTime: number | null;
  recipeType: RecipeType | null;
  recipeSource: string | null;
  ingredientCount: number;
  stepCount: number;
  ingredients: string[];
  preparationSteps: string[];
  imageUuids: string[];
  collections: string[];
  createdOn: string;
  lastChange: string;
  /** How the editor last typed its ingredients; null where no editor saved it since the audit log began. */
  ingredientEntry: 'TEXT' | 'FIELDS' | null;
}

export interface RecipeUpdate {
  title: string;
  servings: number | null;
  preparationTime: number | null;
  totalTime: number | null;
  recipeType: RecipeType | null;
  preparationSteps: string[];
}

export type LinkSource = 'AUTO' | 'USER' | 'ADMIN';

export interface Ingredient {
  id: number;
  name: string;
  ownerUserId: number;
  ownerEmailAddress: string;
  catalogueFoodId: number | null;
  catalogueFoodKey: string | null;
  catalogueFoodName: string | null;
  linkSource: LinkSource | null;
  linkConfidence: number | null;
  linkMatcherVersion: number | null;
  linkedAt: string | null;
  excludedFromNutrition: boolean;
  createdOn: string;
  lastChange: string;
}

export interface NameCleanupLine {
  recipeId: number;
  recipeTitle: string;
  amount: number | null;
  unit: string | null;
  newAmount: number | null;
  newUnit: string | null;
}

export interface NameCleanupProposal {
  ingredientId: number;
  ownerEmailAddress: string;
  lastChange: string;
  name: string;
  proposedName: string;
  /** Null if the name holds none. */
  amount: number | null;
  unit: string | null;
  mergesIntoIngredientId: number | null;
  lines: NameCleanupLine[];
}

export interface NameCleanupDecision {
  ingredientId: number;
  name: string;
  lastChange: string;
}

export interface NameCleanupOutcome {
  renamed: number;
  merged: number;
  linesChanged: number;
  skipped: number;
}

export type CatalogueOrigin = 'DATASET' | 'CUSTOM';
export type CatalogueSourceType = 'BLS' | 'FDC' | 'COOKPAL';

/** Per 100 g; null when unknown. */
export interface Nutrients {
  energyKcal: number | null;
  energyKj: number | null;
  fat: number | null;
  saturatedFat: number | null;
  carbohydrates: number | null;
  sugar: number | null;
  fibre: number | null;
  protein: number | null;
  salt: number | null;
}

export interface CatalogueFoodSummary {
  id: number;
  catalogueKey: string;
  origin: CatalogueOrigin;
  sourceType: CatalogueSourceType | null;
  sourceName: string | null;
  /** Per language its display name. */
  displayNames: Record<string, string>;
  variantOfKey: string | null;
  energyKcal: number | null;
  dietClass: RecipeDiet | null;
  dietClassOrigin: DietClassOrigin | null;
  retired: boolean;
  nameCount: number;
  portionCount: number;
}

export interface CatalogueFoodName {
  languageIsoCode: string;
  name: string;
  display: boolean;
  origin: 'DATASET' | 'ADMIN';
}

export interface CatalogueFoodPortion {
  unitKey: string;
  grams: number;
  origin: 'SOURCE' | 'ESTIMATED' | 'ADMIN';
}

export interface CatalogueFood {
  id: number;
  catalogueKey: string;
  origin: CatalogueOrigin;
  readOnly: boolean;
  sourceType: CatalogueSourceType | null;
  sourceCode: string | null;
  sourceName: string | null;
  variantOfId: number | null;
  variantOfKey: string | null;
  retired: boolean;
  negligible: boolean;
  densityGPerMl: number | null;
  nutrients: Nutrients;
  names: CatalogueFoodName[];
  states: string[];
  portions: CatalogueFoodPortion[];
  linkedIngredients: number;
  createdOn: string;
  lastChange: string;
}

export interface CustomFoodDraft {
  names: {languageIsoCode: string, name: string, display: boolean}[];
  nutrients: Nutrients;
  densityGPerMl: number | null;
  negligible: boolean;
  portions: {unitKey: string, grams: number}[];
}

export type DatasetImportStatus = 'RUNNING' | 'DONE' | 'FAILED';

export interface NutritionDataset {
  label: string;
  checksum: string;
  /** The server's languages. */
  languages: string[];
  foods: number;
  attributions: {source: string, text: string, license: string, licenseUrl: string}[];
  sources: {source: string, release: string, file: string, sha256: string}[];
  imports: {
    checksum: string;
    label: string;
    status: DatasetImportStatus;
    startedAt: string;
    finishedAt: string | null;
    report: string | null;
  }[];
}

export interface FoodReference {
  id: number;
  catalogueKey: string;
  /** Per language its display name. */
  displayNames: Record<string, string>;
  energyKcal: number | null;
  retired: boolean;
}

export type ConfidenceBand = 'SILENT' | 'UNCERTAIN' | 'NONE';

export type RelinkScope =
  | 'NEVER_MATCHED_OR_UNLINKED'
  | 'AUTOMATIC_BELOW_CONFIDENCE'
  | 'ALL_AUTOMATIC'
  | 'RETIRED_FOODS'
  | 'OLDER_MATCHER'
  | 'NAMES_AND_NOTES';

export type ReviewedRunStatus = 'PREVIEWED' | 'APPLIED' | 'REVERTED' | 'DISCARDED';
/** SKIPPED is the run's own decision, never a reviewer's. */
export type ReviewDecision = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'SKIPPED';

/** What every run changing many rows under review shares: preview, decide, apply, revert. */
export interface ReviewedRun {
  id: number;
  status: ReviewedRunStatus;
  proposalCount: number;
  appliedCount: number;
  /** Accepted, but changed since the preview and so left alone by apply. */
  skippedCount: number;
  startedByEmailAddress: string | null;
  createdOn: string;
  appliedAt: string | null;
  revertedAt: string | null;
}

export interface RelinkRun extends ReviewedRun {
  scope: RelinkScope;
  belowConfidence: number | null;
  matcherVersion: number;
  datasetLabel: string | null;
  ingredientCount: number;
  unchangedCount: number;
}

export type RelinkChange = 'NEW_LINK' | 'CHANGED' | 'UNLINKED' | 'CONFIDENCE' | 'NAME_AND_NOTE';
export type RelinkDecision = Exclude<ReviewDecision, 'SKIPPED'>;

export interface RelinkProposal {
  id: number;
  name: string;
  /** Note, new name, new note and lines only for NAME_AND_NOTE, which has no ingredients. */
  note: string | null;
  newName: string | null;
  newNote: string | null;
  language: string | null;
  ingredientCount: number;
  lineCount: number;
  oldFood: FoodReference | null;
  newFood: FoodReference | null;
  newConfidence: number | null;
  band: ConfidenceBand | null;
  change: RelinkChange;
  decision: RelinkDecision;
}

export type RecipeDiet = 'VEGAN' | 'VEGETARIAN' | 'MEAT';
/** ADMIN survives the next dataset release; DATASET is replaced by it. */
export type DietClassOrigin = 'DATASET' | 'ADMIN';
export type ClassificationSource = 'USER' | 'DERIVED';

export type ClassificationScope = 'NEVER_CLASSIFIED' | 'DERIVED_ONLY';
export type ClassificationKind = 'DIET';
/** SKIPPED: a person had decided it, or its ingredients cannot be read. */
export type ClassificationDecision = ReviewDecision;

export interface ClassificationRun extends ReviewedRun {
  kind: ClassificationKind;
  scope: ClassificationScope;
  /** What the values were read from; for diets, the dataset release. */
  basis: string | null;
  /** Left alone at the preview because they cannot be read. */
  unreadableCount: number;
}

export interface ClassificationProposal {
  id: number;
  recipeId: number;
  recipeTitle: string;
  /** Encoded by the run's kind; for a diet run, a RecipeDiet. */
  proposedValue: string | null;
  previousValue: string | null;
  previousSource: ClassificationSource | null;
  decision: ClassificationDecision;
  /** Why the run reached this: the ingredient that decided it, or the one that blocked it. */
  reason: string | null;
}

export type NameRuleKind = 'NEVER_LINK_TO' | 'NOT_A_FOOD' | 'KEEP_AS_WRITTEN';

export interface NameRule {
  id: number;
  name: string;
  kind: NameRuleKind;
  food: FoodReference | null;
  createdByEmailAddress: string | null;
  createdOn: string;
}

export interface UnmatchedName {
  name: string;
  language: string | null;
  userCount: number;
  useCount: number;
  ingredientIds: number[];
  candidates: {food: FoodReference, confidence: number}[];
}

export interface UserCorrection {
  name: string;
  language: string | null;
  /** Null when excluded. */
  food: FoodReference | null;
  userCount: number;
  matcherFood: FoodReference | null;
  matcherConfidence: number | null;
}

export type RecipeNutritionStatus = 'COMPLETE' | 'INCOMPLETE' | 'UNAVAILABLE';

export interface Coverage {
  recipeCount: number;
  recipesByStatus: Record<RecipeNutritionStatus, number>;
  lineCount: number;
  warningLineCount: number;
  /** A line status, or a flag of a resolved line. */
  warningCauses: Count[];
  namesCausingWarnings: Count[];
}

export interface Share {
  shareId: string;
  shareUrl: string;
  recipeId: number;
  recipeTitle: string;
  ownerUserId: number;
  ownerEmailAddress: string;
  createdOn: string;
  expiresAt: string;
  expired: boolean;
  accessCount: number;
}

export interface HouseholdMember {
  userId: number;
  emailAddress: string;
  shareRecipes: boolean;
}

export interface Household {
  id: string;
  name: string;
  createdOn: string;
  memberCount: number;
  members: HouseholdMember[];
}

export interface ShareStatistics {
  totalShares: number;
  totalAccesses: number;
  expiringSoon: number;
}

export interface BringExport {
  id: string;
  ownerUserId: number | null;
  ownerEmailAddress: string | null;
  baseAmount: number;
  ingredients: string[];
  ingredientCount: number;
  createdOn: string;
  expiresAt: string | null;
  expired: boolean;
}

export type MlJobStatus = 'QUEUED' | 'PROCESSING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

export interface MlJob {
  id: string;
  ownerUserId: number | null;
  ownerEmailAddress: string | null;
  jobType: string;
  status: MlJobStatus;
  remoteJobId: string | null;
  queuePosition: number | null;
  errorCode: string | null;
  errorMessage: string | null;
  errorRetryable: boolean;
  countsTowardsQuota: boolean;
  finished: boolean;
  hasResult: boolean;
  createdOn: string;
  finishedAt: string | null;
}

export interface MlStatistics {
  available: boolean;
  totalJobs: number;
  jobsByStatus: Record<MlJobStatus, number>;
  recentFailures: {
    id: string;
    jobType: string;
    code: string;
    message: string;
    failedAt: string;
  }[];
}

export type ScanAllowance = 'SCANS' | 'PACKAGES';

export interface MlQuota {
  /** Per person; 0 means no limit. */
  dailyLimits: Record<ScanAllowance, number>;
  users: {
    userId: number;
    emailAddress: string;
    used: Partial<Record<ScanAllowance, number>>;
  }[];
}

export interface SelfInfo {
  email: string;
  roles: string[];
}

export type SignupMode = 'OPEN' | 'INVITATION_ONLY';

/** The public part of the instance state, readable without signing in. */
export interface InstanceInfo {
  setupRequired: boolean;
  signupMode: SignupMode;
  mailEnabled: boolean;
}

export interface InstanceSettings {
  signupMode: SignupMode;
}

/** What the instance is configured with. The server never includes a secret. */
export interface InstanceOverview {
  version: string | null;
  apiLevel: number;
  instanceUrl: {configured: string | null, effective: string};
  registration: {signupMode: SignupMode, confirmation: 'MAIL' | 'ADMIN_APPROVAL'};
  mail: {
    configured: boolean;
    /** Configured and usable: mails also need INSTANCE_URL for their links. */
    enabled: boolean;
    host: string | null;
    port: number | null;
    protocol: string | null;
    startTls: boolean | null;
    from: string | null;
  };
  features: {
    sharing: boolean;
    households: boolean;
    apiKeys: boolean;
    recipeScan: {configured: boolean, enabled: boolean};
    ingredientScan: {configured: boolean, enabled: boolean};
    packageScan: {configured: boolean, enabled: boolean};
    /** Kitchen tools work without an account (TOOLS_PUBLIC). */
    publicTools: boolean;
  };
  services: {recipeImportUrl: string | null, scanServiceUrl: string | null};
  legal: {directory: string, documents: {document: string, published: boolean}[]};
  limits: {maxUploadMb: number, maxImageMb: number};
  /** Null unless GOOGLE_CLIENT_ID is set. */
  googleSignIn: {clientId: string, androidClientId: string | null} | null;
  /** 0 when accounts are never deleted for disuse. */
  retention: {inactiveAccountMonths: number};
  liveUpdates: LiveUpdates;
}

/** Open shopping list connections at this moment; null counts when live updates are off. */
export interface LiveUpdates {
  enabled: boolean;
  connections: number | null;
  people: number | null;
  lists: number | null;
  /** What the server accepts at once, ordinary requests included. */
  maxConnections: number;
}

export type InstanceCheckKind = 'MAIL' | 'RECIPE_IMPORT' | 'SCAN_SERVICE';

export interface InstanceCheck {
  check: InstanceCheckKind;
  status: 'OK' | 'FAILED' | 'NOT_CONFIGURED';
  detail: string | null;
}

export interface StorageFolder {
  files: number;
  bytes: number;
}

/** The disk holding the images. */
export interface StorageDisk {
  /** What the server may still write there. */
  usableBytes: number;
  totalBytes: number;
}

/** A part that could not be measured is null. */
export interface StorageUsage {
  measuredAt: string;
  images: StorageFolder | null;
  thumbnails: StorageFolder | null;
  databaseBytes: number | null;
  largestTables: {name: string, bytes: number}[] | null;
  disk: StorageDisk | null;
}

export interface StorageReport {
  lastMeasurement: StorageUsage | null;
}

/** Bytes of a download, else entries. The total is null when unknown. */
export interface UpdateProgress {
  step: 'CHECKING' | 'DOWNLOADING' | 'STORING';
  file: string | null;
  done: number;
  total: number | null;
}

export interface UpdateStatus {
  running: UpdateProgress | null;
  /** Null until the first one since the server started; its failure is null when everything is up to date. */
  lastCheck: {at: string, failure: string | null} | null;
}

export interface Downloads {
  /** Day and count are null while there is no data. */
  openFoodFacts: {enabled: boolean, exported: string | null, products: number | null, update: UpdateStatus};
  /** A model without a size is not downloaded. */
  voiceModels: {
    enabled: boolean;
    models: {language: string, name: string, bytes: number | null}[];
    update: UpdateStatus;
  };
}

export interface Invitation {
  id: string;
  link: string;
  /** Null once the administrator who created it is deleted. */
  createdBy: string | null;
  createdOn: string;
  expiresAt: string;
}

export interface InvitationDraft {
  validForDays: number;
  sendTo: string | null;
}

export interface PasswordResetLink {
  link: string;
  mailed: boolean;
}

/** One group of a grouped count: an action, a host, a reason, a day. */
export interface Count {
  key: string;
  count: number;
}

/** Every action the audit log knows, as the server's AuditAction enum spells them. */
export const AUDIT_ACTIONS = [
  'INSTANCE_SET_UP', 'SIGNED_UP', 'SIGNED_IN', 'SIGNED_IN_WITH_GOOGLE', 'SIGNED_OUT',
  'PASSWORD_RESET_REQUESTED', 'PASSWORD_RESET', 'PASSWORD_CHANGED', 'ACTIVATION_LINK_RESENT', 'DISPLAY_NAME_CHANGED',
  'SHOPPING_SETTINGS_CHANGED', 'LANGUAGE_CHANGED', 'ONBOARDING_COMPLETED', 'ACCOUNT_DELETED', 'API_KEY_CREATED', 'API_KEY_REVOKED',
  'RECIPE_CREATED', 'RECIPE_UPDATED', 'RECIPE_NOTE_SAVED', 'RECIPE_DELETED', 'RECIPE_IMPORTED', 'RECIPE_COPIED', 'RECIPE_SHARED',
  'RECIPE_SHARE_REVOKED', 'SHARED_RECIPE_IMPORTED', 'RECIPE_FAVOURITE_ADDED', 'RECIPE_FAVOURITE_REMOVED',
  'RECIPE_COOKED_ADDED', 'RECIPE_COOKED_REMOVED', 'RECIPE_COLLECTION_CREATED', 'RECIPE_COLLECTION_UPDATED',
  'RECIPE_COLLECTION_RECIPES_CHANGED', 'RECIPE_COLLECTION_DELETED', 'RECIPE_IMAGE_UPLOADED', 'RECIPE_IMAGE_DELETED', 'INGREDIENT_CREATED', 'INGREDIENT_LINKED',
  'INGREDIENT_PORTION_SET', 'INGREDIENT_PORTION_REMOVED', 'RECIPE_SCAN_STARTED', 'RECIPE_SCAN_REFINED', 'RECIPE_SCAN_OUTCOME_REPORTED',
  'INGREDIENT_SCAN_STARTED', 'NUTRITION_LABEL_SCAN_STARTED', 'PACKAGE_FRONT_SCAN_STARTED', 'SCAN_CANCELLED', 'SCAN_TRAINING_DATA_DELETED', 'WEEKPLAN_DAY_SAVED', 'PLANNING_PROFILE_CREATED',
  'PLANNING_PROFILE_UPDATED', 'PLANNING_PROFILE_DELETED', 'PLAN_DRAFT_GENERATED', 'PLAN_DRAFT_SLOT_REROLLED',
  'PLAN_DRAFT_SLOT_LOCKED', 'PLAN_DRAFT_GAP_TOGGLED', 'PLAN_DRAFT_REROLLED', 'PLAN_DRAFT_ACCEPTED',
  'PLAN_DRAFT_DISCARDED', 'SHOPPING_LIST_CREATED', 'SHOPPING_LIST_RENAMED', 'SHOPPING_LIST_DELETED',
  'SHOPPING_OPS_APPLIED', 'SHOPPING_LINES_IMPORTED', 'SHOPPING_SUGGESTION_POSTPONED', 'SHOPPING_SUGGESTION_MUTE_SET',
  'SHOPPING_STAPLE_FORGOTTEN', 'BRING_EXPORT_CREATED', 'BRING_LINES_EXPORT_CREATED', 'HOUSEHOLD_CREATED',
  'HOUSEHOLD_RENAMED', 'HOUSEHOLD_SHARING_SET', 'HOUSEHOLD_MEMBER_REMOVED', 'HOUSEHOLD_INVITE_CREATED',
  'HOUSEHOLD_INVITE_REVOKED', 'HOUSEHOLD_INVITE_ACCEPTED', 'ADMIN_SETTINGS_CHANGED', 'ADMIN_TEST_MAIL_SENT',
  'ADMIN_STORAGE_MEASURED', 'ADMIN_OPEN_FOOD_FACTS_UPDATE_STARTED', 'ADMIN_VOICE_MODEL_DOWNLOAD_STARTED',
  'ADMIN_BACKUP_SETTINGS_CHANGED', 'ADMIN_BACKUP_TAKEN', 'ADMIN_USER_DATA_EXPORTED',
  'ADMIN_BACKUP_DOWNLOADED', 'ADMIN_BACKUP_DELETED', 'ADMIN_BACKUP_UPLOADED', 'ADMIN_BACKUP_RESTORED',
  'ADMIN_INVITATION_CREATED', 'ADMIN_INVITATION_REVOKED', 'ADMIN_USER_UPDATED',
  'ADMIN_USER_DELETED', 'ADMIN_USER_ACTIVATED', 'ADMIN_USER_DEACTIVATED', 'ADMIN_PASSWORD_RESET_CREATED',
  'ADMIN_RECIPE_UPDATED', 'ADMIN_RECIPE_DELETED', 'ADMIN_SHARE_REVOKED', 'ADMIN_HOUSEHOLD_DISSOLVED',
  'ADMIN_BRING_EXPORT_DELETED', 'ADMIN_SCAN_RESET', 'ADMIN_SCAN_DELETED', 'ADMIN_SCAN_ALLOWANCE_RESET',
  'ADMIN_INGREDIENT_DELETED', 'ADMIN_INGREDIENT_LINKED', 'ADMIN_INGREDIENT_CLEANUP_APPLIED', 'ADMIN_NAME_RULE_ADDED',
  'ADMIN_NAME_RULE_DELETED', 'ADMIN_FOOD_CREATED', 'ADMIN_FOOD_UPDATED', 'ADMIN_FOOD_DELETED', 'ADMIN_FOOD_NAME_ADDED',
  'ADMIN_FOOD_NAME_REMOVED', 'ADMIN_FOOD_DIET_CLASS_SET', 'ADMIN_FOOD_MERGED', 'ADMIN_CLASSIFICATION_RUN_STARTED',
  'ADMIN_CLASSIFICATION_DECIDED', 'ADMIN_CLASSIFICATION_RUN_APPLIED', 'ADMIN_CLASSIFICATION_RUN_REVERTED',
  'ADMIN_CLASSIFICATION_RUN_DISCARDED', 'ADMIN_RELINK_RUN_STARTED', 'ADMIN_RELINK_DECIDED', 'ADMIN_RELINK_RUN_APPLIED',
  'ADMIN_RELINK_RUN_REVERTED', 'ADMIN_RELINK_RUN_DISCARDED',
] as const;

export type AuditAction = typeof AUDIT_ACTIONS[number];
export const AUDIT_OUTCOMES = ['SUCCEEDED', 'REFUSED', 'FAILED'] as const;
export type AuditOutcome = typeof AUDIT_OUTCOMES[number];
export type AuditCredential = 'SESSION' | 'API_KEY' | 'NONE';

export interface AuditEntry {
  id: number;
  at: string;
  userId: number | null;
  emailAddress: string | null;
  householdId: string | null;
  householdName: string | null;
  action: AuditAction;
  outcome: AuditOutcome;
  status: number;
  reason: string | null;
  credential: AuditCredential;
  targetType: string | null;
  targetId: string | null;
  details: Record<string, string | number | boolean>;
}

/** A type, not an interface, so it passes as query parameters. Several values are comma separated. */
export type AuditSearch = {
  action?: string;
  outcome?: string;
  credential?: string;
  userId?: string;
  from?: string;
  to?: string;
  q?: string;
  /** "property,asc" or "property,desc". */
  sort: string;
  page: number;
  size: number;
};

/** One page of a list paged on the server, as Spring Data's PagedModel. */
export interface PagedModel<T> {
  content: T[];
  page: {size: number, number: number, totalElements: number, totalPages: number};
}

/** People and counts over the last 30 days unless named otherwise. */
export interface AuditStatistics {
  peopleToday: number;
  peopleLast7Days: number;
  peopleLast30Days: number;
  changes: number;
  refused: number;
  failed: number;
  changesPerDay: Count[];
  byCredential: Count[];
  actions: Count[];
  reasons: Count[];
  failingActions: Count[];
}

/** Whose a list or a plan is: one person's or one household's; the other half is null. */
export interface Scope {
  userId: number | null;
  emailAddress: string | null;
  householdId: string | null;
  householdName: string | null;
}

export interface AdminShoppingList {
  id: number;
  /** Null for a default list nobody renamed. */
  name: string | null;
  scope: Scope;
  itemsOnList: number;
  boughtRecently: number;
  regularItems: number;
  peopleChanging: number;
  createdOn: string | null;
  lastChange: string | null;
}

export interface ShoppingRegular {
  id: number;
  name: string;
  listName: string | null;
  scope: Scope;
  /** Null until enough purchases show a rhythm. */
  everyDays: number | null;
  lastBoughtAt: string | null;
  suggestAt: string | null;
  state: 'SUGGESTING' | 'MUTED' | 'NO_RHYTHM';
}

/** Behavior over the last 30 days, state now. */
export interface ShoppingStatistics {
  lists: number;
  householdLists: number;
  peopleWithAList: number;
  itemsOnLists: number;
  regularsWithARhythm: number;
  listsWithARhythm: number;
  mutedRegulars: number;
  staples: number;
  medianSecondsListedToBought: number | null;
  listsChanged: number;
  peopleChangingLists: number;
  addedTyped: number;
  addedFromSuggestion: number;
  addedForMeal: number;
  addedForRecipe: number;
  itemsBought: number;
  itemsRemoved: number;
  bringExports: number;
  householdListsInJointUse: number;
  suggestionsPostponed: number;
  suggestionsMuted: number;
}

export interface Weekplan {
  scope: Scope;
  plannedDays: number;
  recipeMeals: number;
  quickMeals: number;
  leftoverMeals: number;
  firstDate: string;
  lastDate: string;
  lastChange: string | null;
  draftsGenerated: number;
  draftsAccepted: number;
}

/** Behavior over the last 30 days, state over all planned days. */
export interface WeekplanStatistics {
  personalPlans: number;
  householdPlans: number;
  plannedDays: number;
  recipeMeals: number;
  quickMeals: number;
  leftoverMeals: number;
  medianDaysPlannedAhead: number | null;
  peoplePlanning: number;
  daySaves: number;
  draftsGenerated: number;
  draftsRerolled: number;
  slotsRerolled: number;
  draftsAccepted: number;
  draftsDiscarded: number;
  itemsListedForMeals: number;
}

/** What a rule can ask of a recipe. */
export type CollectionFilter = 'TIME' | 'MEAL' | 'DIET' | 'INGREDIENTS' | 'FAVOURITES' | 'LONG_NOT_COOKED' | 'CALORIES' |
  'MACRO_STYLE' | 'COLLECTIONS';

export interface RecipeCollection {
  id: number;
  title: string;
  ownerEmailAddress: string;
  automatic: boolean;
  /** Null for an automatic one: the app works out what is in it. */
  recipes: number | null;
  /** What fills an automatic one. */
  filters: CollectionFilter[];
  onStartPage: boolean;
  hiddenInAHousehold: boolean;
  createdOn: string | null;
  lastChange: string | null;
}

/** Behavior over the last 30 days, state over all collections. */
export interface RecipeCollectionStatistics {
  filledByHand: number;
  automatic: number;
  people: number;
  /** Recipes put in at least one. */
  recipesInCollections: number;
  empty: number;
  onStartPage: number;
  hiddenInAHousehold: number;
  /** How many automatic collections use each filter. */
  filters: Count[];
  peopleChanging: number;
  created: number;
  recipeChanges: number;
  settingsChanges: number;
  deleted: number;
}

/** Attempts over the last 30 days; recipes with a source link over all recipes. */
export interface ImportStatistics {
  attemptsByOutcome: Record<AuditOutcome, number>;
  /** Succeeded attempts that saved a recipe; the drafts were only shown. */
  saved: number;
  drafts: number;
  reasons: Count[];
  inputs: Count[];
  importers: Count[];
  peopleImporting: number;
  hosts: Count[];
  unsuccessfulHosts: Count[];
  recipes: number;
  recipesWithSourceLink: number;
  sourceHosts: Count[];
  /** Null when recipe scanning is not set up. */
  scansByStatus: Record<MlJobStatus, number> | null;
}

/** Sign ins used within the chosen days, by the API level their app sent last. */
export interface ApiLevels {
  /** The server's own level and the oldest app level it still serves. */
  server: {level: number, minClientLevel: number};
  /** Newest level first; a null level is sign ins that sent none: apps from before API levels, the admin panel. */
  inUse: {level: number | null, signIns: number}[];
}

export type BackupContent = 'DATABASE' | 'DATABASE_AND_IMAGES' | 'USER_DATA';
export type InstanceBackupContent = Exclude<BackupContent, 'USER_DATA'>;
export type BackupOrigin = 'MANUAL' | 'AUTOMATIC' | 'UPLOADED';
export type BackupRhythm = 'OFF' | 'DAILY' | 'WEEKLY';
export type DayOfWeek = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

export interface Backup {
  id: string;
  origin: BackupOrigin;
  content: BackupContent;
  createdAt: string;
  appVersion: string | null;
  schemaVersion: string;
  /** Restoring it brings its database up to the server's version. */
  olderDatabase: boolean;
  /** Whose data it holds; null for a backup of the instance. */
  userId: number | null;
  encrypted: boolean;
  bytes: number;
}

export interface BackupJob {
  kind: 'BACKUP' | 'RESTORE';
  startedAt: string;
}

export interface BackupsOverview {
  backups: Backup[];
  running: BackupJob | null;
  /** Null unless the last job failed. */
  lastFailure: (BackupJob & {reason: string}) | null;
  /** The backup folder is not mounted, so the backups go when the container is recreated. */
  lostWithContainer: boolean;
}

export interface BackupSettings {
  rhythm: BackupRhythm;
  dayOfWeek: DayOfWeek;
  timeOfDay: string;
  timeZone: string;
  content: InstanceBackupContent;
  encrypted: boolean;
  keptBackups: number;
}

/** A null password keeps the one already set. */
export type BackupSettingsUpdate = BackupSettings & {password: string | null};

export type Feature = 'FOOD_DIARY';
export type FeatureAudience = 'NOBODY' | 'SELECTED' | 'EVERYBODY';

/** A feature that is still being tried out, and who has it. */
export interface FeatureRelease {
  feature: Feature;
  audience: FeatureAudience;
  /** They have it while the audience is SELECTED. */
  testers: FeatureTester[];
  /** How many accounts use it. */
  turnedOn: number;
}

export interface FeatureTester {
  userId: number;
  emailAddress: string;
  lastActiveAt: string | null;
  since: string;
}

export interface ScannedProducts {
  /** How many households have to enter the same before everybody sees a product. */
  confirmations: number;
  products: ScannedProduct[];
}

export type ProductProgress = 'WAITING' | 'DIFFERENT_NAMES' | 'SHARED';

export type PortionKind = 'PIECE' | 'SLICE' | 'BAR' | 'PORTION' | 'PACKAGE' | 'WEIGHED';

/** In the unit of the product. */
export interface ProductSizes {
  packageSize: number | null;
  /** How people usually have it, and how much one is; no amount for PACKAGE and WEIGHED. */
  portion: {kind: PortionKind, amount: number | null} | null;
}

export interface ScannedProduct extends ProductSizes {
  id: number;
  barcode: string;
  name: string;
  /** Null for one with values of its own. */
  linkedFood: FoodReference | null;
  nutrients: Nutrients;
  unit: 'GRAM' | 'MILLILITRE';
  progress: ProductProgress;
  /** How many entered the same; 0 once it is shared. */
  households: number;
}
