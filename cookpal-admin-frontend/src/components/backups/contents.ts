import {BackupContent, InstanceBackupContent} from '../../api';

export const INSTANCE_CONTENT_OPTIONS: {value: InstanceBackupContent, label: string}[] = [
  {value: 'DATABASE_AND_IMAGES', label: 'Database and recipe images'},
  {value: 'DATABASE', label: 'Database only'},
];

export const CONTENT_OPTIONS: {value: BackupContent, label: string}[] = [
  ...INSTANCE_CONTENT_OPTIONS,
  {value: 'USER_DATA', label: 'Data of one user'},
];

export const contentLabel = (content: BackupContent) =>
  CONTENT_OPTIONS.find((option) => option.value === content)!.label;

export const PASSWORD_HINT = 'At least 8 characters. Without it the backup can\'t be opened.';
