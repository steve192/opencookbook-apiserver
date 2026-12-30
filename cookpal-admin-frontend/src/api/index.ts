import {ApiError, http} from './HttpClient';
import {
  AdminShoppingList,
  ApiLevels,
  AuditEntry,
  AuditSearch,
  AuditStatistics,
  Backup,
  BackupSettings,
  BackupSettingsUpdate,
  BackupsOverview,
  BringExport,
  CatalogueFood,
  CatalogueFoodSummary,
  Coverage,
  CustomFoodDraft,
  Downloads,
  Ingredient,
  MlJob,
  MlQuota,
  MlStatistics,
  NameCleanupDecision,
  NameCleanupOutcome,
  NameCleanupProposal,
  NameRule,
  NameRuleKind,
  NutritionDataset,
  PagedModel,
  ProductSizes,
  Recipe,
  RecipeCollection,
  RecipeCollectionStatistics,
  RecipeUpdate,
  ClassificationDecision,
  ClassificationKind,
  ClassificationProposal,
  ClassificationRun,
  ClassificationScope,
  RecipeDiet,
  Feature,
  FeatureAudience,
  FeatureRelease,
  RelinkDecision,
  RelinkProposal,
  RelinkRun,
  RelinkScope,
  SelfInfo,
  Household,
  ImportStatistics,
  InstanceBackupContent,
  InstanceCheck,
  InstanceInfo,
  InstanceOverview,
  InstanceSettings,
  StorageReport,
  Invitation,
  InvitationDraft,
  PasswordResetLink,
  ScannedProducts,
  Share,
  ShareStatistics,
  ShoppingRegular,
  ShoppingStatistics,
  User,
  UserAccount,
  UnmatchedName,
  UserCorrection,
  UserUpdate,
  Weekplan,
  WeekplanStatistics,
} from './types';

export const UsersApi = {
  getAll: () => http.get<User[]>('/admin/users'),
  update: (userId: number, update: UserUpdate) =>
    http.put<UserAccount>(`/admin/users/${userId}`, update),
  activate: (userId: number) => http.post<UserAccount>(`/admin/users/${userId}/activate`),
  deactivate: (userId: number) => http.post<UserAccount>(`/admin/users/${userId}/deactivate`),
  createPasswordReset: (userId: number) =>
    http.post<PasswordResetLink>(`/admin/users/${userId}/password-reset`),
  delete: (userId: number) => http.delete<void>(`/admin/users/${userId}`),
};

export const RecipesApi = {
  getAll: () => http.get<Recipe[]>('/admin/recipes'),
  update: (id: number, update: RecipeUpdate) => http.put<Recipe>(`/admin/recipes/${id}`, update),
  delete: (id: number) => http.delete<void>(`/admin/recipes/${id}`),
  thumbnail: (uuid: string) => http.getImageAsDataUri(`/recipes-images/thumbnail/${uuid}`),
  image: (uuid: string) => http.getImageAsDataUri(`/recipes-images/${uuid}`),
};

export const RecipeCollectionsApi = {
  getAll: () => http.get<RecipeCollection[]>('/admin/recipe-collections'),
  statistics: () => http.get<RecipeCollectionStatistics>('/admin/recipe-collections/statistics'),
};

export const IngredientsApi = {
  getAll: () => http.get<Ingredient[]>('/admin/ingredients'),
  delete: (id: number) => http.delete<void>(`/admin/ingredients/${id}`),
  link: (id: number, catalogueFoodId: number) =>
    http.put<Ingredient>(`/admin/ingredients/${id}/link`, {catalogueFoodId}),
  exclude: (id: number) => http.put<Ingredient>(`/admin/ingredients/${id}/link`, {excluded: true}),
  nameCleanupPreview: () => http.get<NameCleanupProposal[]>('/admin/ingredients/name-cleanup'),
  applyNameCleanup: (decisions: NameCleanupDecision[]) =>
    http.post<NameCleanupOutcome>('/admin/ingredients/name-cleanup/apply', {decisions}),
};

export const CatalogueApi = {
  getFoods: () => http.get<CatalogueFoodSummary[]>('/admin/catalogue/foods'),
  getFood: (id: number) => http.get<CatalogueFood>(`/admin/catalogue/foods/${id}`),
  create: (food: CustomFoodDraft) => http.post<CatalogueFood>('/admin/catalogue/foods', food),
  update: (id: number, food: CustomFoodDraft) =>
    http.put<CatalogueFood>(`/admin/catalogue/foods/${id}`, food),
  delete: (id: number) => http.delete<void>(`/admin/catalogue/foods/${id}`),
  addName: (id: number, languageIsoCode: string, name: string) =>
    http.post<CatalogueFood>(`/admin/catalogue/foods/${id}/names`, {languageIsoCode, name}),
  removeName: (id: number, languageIsoCode: string, name: string) =>
    http.delete<CatalogueFood>(`/admin/catalogue/foods/${id}/names`, {languageIsoCode, name}),
  merge: (id: number, targetId: number) =>
    http.post<CatalogueFood>(`/admin/catalogue/foods/${id}/merge`, {targetId}),
  classify: (id: number, dietClass: RecipeDiet | null) =>
    http.put<CatalogueFood>(`/admin/catalogue/foods/${id}/diet-class`, {dietClass}),
  dataset: () => http.get<NutritionDataset>('/admin/catalogue/dataset'),
};

export const ClassificationApi = {
  getRuns: () => http.get<ClassificationRun[]>('/admin/recipes/classification-runs'),
  preview: (kind: ClassificationKind, scope: ClassificationScope) =>
    http.post<ClassificationRun>('/admin/recipes/classification-runs', {kind, scope}),
  getRun: (id: number) => http.get<ClassificationRun>(`/admin/recipes/classification-runs/${id}`),
  getProposals: (id: number) =>
    http.get<ClassificationProposal[]>(`/admin/recipes/classification-runs/${id}/proposals`),
  decide: (id: number, proposalIds: number[], decision: ClassificationDecision) =>
    http.post<ClassificationProposal[]>(`/admin/recipes/classification-runs/${id}/decisions`,
        {proposalIds, decision}),
  apply: (id: number) => http.post<ClassificationRun>(`/admin/recipes/classification-runs/${id}/apply`),
  revert: (id: number) => http.post<ClassificationRun>(`/admin/recipes/classification-runs/${id}/revert`),
  discard: (id: number) => http.post<ClassificationRun>(`/admin/recipes/classification-runs/${id}/discard`),
};

export const RelinkApi = {
  getRuns: () => http.get<RelinkRun[]>('/admin/nutrition/relink-runs'),
  preview: (scope: RelinkScope, belowConfidence: number | null) =>
    http.post<RelinkRun>('/admin/nutrition/relink-runs', {scope, belowConfidence}),
  getRun: (id: number) => http.get<RelinkRun>(`/admin/nutrition/relink-runs/${id}`),
  getProposals: (id: number) => http.get<RelinkProposal[]>(`/admin/nutrition/relink-runs/${id}/proposals`),
  decide: (id: number, proposalIds: number[], decision: RelinkDecision, remember: boolean) =>
    http.post<RelinkProposal[]>(`/admin/nutrition/relink-runs/${id}/decisions`, {proposalIds, decision, remember}),
  getSampleRecipes: (id: number, proposalId: number) =>
    http.get<Recipe[]>(`/admin/nutrition/relink-runs/${id}/proposals/${proposalId}/recipes`),
  apply: (id: number) => http.post<RelinkRun>(`/admin/nutrition/relink-runs/${id}/apply`),
  revert: (id: number) => http.post<RelinkRun>(`/admin/nutrition/relink-runs/${id}/revert`),
  discard: (id: number) => http.post<RelinkRun>(`/admin/nutrition/relink-runs/${id}/discard`),
};

export const NameRulesApi = {
  getAll: () => http.get<NameRule[]>('/admin/nutrition/name-rules'),
  add: (name: string, kind: NameRuleKind, catalogueFoodId: number | null) =>
    http.post<NameRule>('/admin/nutrition/name-rules', {name, kind, catalogueFoodId}),
  delete: (id: number) => http.delete<void>(`/admin/nutrition/name-rules/${id}`),
};

export const NutritionReportsApi = {
  unmatchedNames: () => http.get<UnmatchedName[]>('/admin/nutrition/unmatched-names'),
  userCorrections: () => http.get<UserCorrection[]>('/admin/nutrition/user-corrections'),
  namesExport: () => http.get<string>('/admin/nutrition/names-export'),
  coverage: () => http.get<Coverage>('/admin/nutrition/coverage'),
};

export const SharesApi = {
  getAll: () => http.get<Share[]>('/admin/shares'),
  statistics: () => http.get<ShareStatistics>('/admin/shares/statistics'),
  revoke: (shareId: string) => http.delete<void>(`/admin/shares/${shareId}`),
};

export const HouseholdsApi = {
  getAll: () => http.get<Household[]>('/admin/households'),
  dissolve: (householdId: string) => http.delete<void>(`/admin/households/${householdId}`),
};

export const BringExportsApi = {
  getAll: () => http.get<BringExport[]>('/admin/bringexports'),
  delete: (id: string) => http.delete<void>(`/admin/bringexports/${id}`),
};

export const MlApi = {
  statistics: () => http.get<MlStatistics>('/admin/ml'),
  quota: () => http.get<MlQuota>('/admin/ml/quota'),
  resetQuota: (userId: number) => http.post<MlQuota>(`/admin/ml/quota/${userId}/reset`),
  getJobs: () => http.get<MlJob[]>('/admin/ml/jobs'),
  resetJob: (id: string) => http.post<MlJob>(`/admin/ml/jobs/${id}/reset`),
  deleteJob: (id: string) => http.delete<void>(`/admin/ml/jobs/${id}`),
};

export const DownloadsApi = {
  overview: () => http.get<Downloads>('/admin/downloads'),
  updateOpenFoodFacts: () => http.post<void>('/admin/downloads/open-food-facts'),
  downloadVoiceModels: () => http.post<void>('/admin/downloads/voice-models'),
};

export const InstanceApi = {
  info: () => http.get<InstanceInfo>('/instance'),
  setup: (emailAddress: string, password: string) => http.post<void>('/setup', {emailAddress, password}),
  overview: () => http.get<InstanceOverview>('/admin/instance'),
  checks: () => http.get<InstanceCheck[]>('/admin/instance/checks'),
  sendTestMail: () => http.post<void>('/admin/instance/test-mail'),
  storage: () => http.get<StorageReport>('/admin/instance/storage'),
  measureStorage: () => http.post<void>('/admin/instance/storage/measure'),
  settings: () => http.get<InstanceSettings>('/admin/settings'),
  updateSettings: (settings: InstanceSettings) => http.put<InstanceSettings>('/admin/settings', settings),
};

// Small enough for the upload limit of any proxy in between.
const UPLOAD_PIECE_BYTES = 5 * 1024 * 1024;

const restoreApiAt = (path: string) => ({
  overview: () => http.get<BackupsOverview>(path),
  restore: (id: string, password: string | null) => http.post<void>(path + '/' + id + '/restore', {password}),
  /** @param onProgress told the share sent so far, from 0 to 1 */
  upload: async (file: File, onProgress: (sent: number) => void) => {
    const {id} = await http.post<{id: string}>(path + '/uploads');
    for (let offset = 0; offset < file.size; offset += UPLOAD_PIECE_BYTES) {
      onProgress(offset / file.size);
      await http.putPiece(path + '/uploads/' + id, offset, file.slice(offset, offset + UPLOAD_PIECE_BYTES));
    }
    return http.post<Backup>(path + '/uploads/' + id + '/complete');
  },
});

export type RestoreApi = ReturnType<typeof restoreApiAt>;

/** Works without an account, until the instance is set up. */
export const SetupBackupsApi = restoreApiAt('/setup/backups');

export const BackupsApi = {
  ...restoreApiAt('/admin/backups'),
  take: (content: InstanceBackupContent, password: string | null) =>
    http.post<void>('/admin/backups', {content, password}),
  exportUserData: (userId: number, password: string | null) =>
    http.post<void>('/admin/backups/user-exports', {userId, password}),
  download: async (id: string) => {
    // Renews a token that ran out. A refusal is reported here, as the browser would leave the panel to show it.
    const {backups} = await BackupsApi.overview();
    if (!backups.some((backup) => backup.id === id)) {
      throw new ApiError('The backup is gone', 404);
    }
    http.download('/admin/backups/' + id + '/file');
  },
  delete: (id: string) => http.delete<void>('/admin/backups/' + id),
  settings: () => http.get<BackupSettings>('/admin/backups/settings'),
  updateSettings: (settings: BackupSettingsUpdate) => http.put<BackupSettings>('/admin/backups/settings', settings),
};

export const AuditLogApi = {
  search: (search: AuditSearch) => http.get<PagedModel<AuditEntry>>('/admin/audit-log', search),
  statistics: () => http.get<AuditStatistics>('/admin/audit-log/statistics'),
};

export const ShoppingApi = {
  lists: () => http.get<AdminShoppingList[]>('/admin/shopping/lists'),
  regulars: () => http.get<ShoppingRegular[]>('/admin/shopping/regulars'),
  statistics: () => http.get<ShoppingStatistics>('/admin/shopping/statistics'),
};

export const WeekplansApi = {
  getAll: () => http.get<Weekplan[]>('/admin/weekplans'),
  statistics: () => http.get<WeekplanStatistics>('/admin/weekplans/statistics'),
};

export const ImportsApi = {
  statistics: () => http.get<ImportStatistics>('/admin/imports/statistics'),
};

export const InvitationsApi = {
  getAll: () => http.get<Invitation[]>('/admin/invitations'),
  create: (draft: InvitationDraft) => http.post<Invitation>('/admin/invitations', draft),
  revoke: (id: string) => http.delete<void>(`/admin/invitations/${id}`),
};

export const FeaturesApi = {
  getAll: () => http.get<FeatureRelease[]>('/admin/features'),
  setAudience: (feature: Feature, audience: FeatureAudience) =>
    http.put<FeatureRelease>(`/admin/features/${feature}`, {audience}),
  addTester: (feature: Feature, userId: number) =>
    http.put<FeatureRelease>(`/admin/features/${feature}/testers/${userId}`, undefined),
  removeTester: (feature: Feature, userId: number) =>
    http.delete<FeatureRelease>(`/admin/features/${feature}/testers/${userId}`),
};

export const ScannedProductsApi = {
  getAll: () => http.get<ScannedProducts>('/admin/diary-foods'),
  shareNow: (id: number) => http.post<ScannedProducts>(`/admin/diary-foods/${id}/share`),
  setSizes: (id: number, sizes: ProductSizes) => http.put<ScannedProducts>(`/admin/diary-foods/${id}/sizes`, sizes),
  delete: (id: number) => http.delete<ScannedProducts>(`/admin/diary-foods/${id}`),
  setConfirmations: (households: number) =>
    http.put<ScannedProducts>('/admin/diary-foods/confirmations', {households}),
};

export const ApiLevelsApi = {
  inUse: (days: number) => http.get<ApiLevels>(`/admin/api-levels?days=${days}`),
};

export const AccountApi = {
  signIn: (emailAddress: string, password: string) => http.signIn(emailAddress, password),
  signOut: () => http.signOut(),
  self: () => http.get<SelfInfo>('/users/self'),
};

export * from './types';
export {ApiError, errorMessage} from './HttpClient';
