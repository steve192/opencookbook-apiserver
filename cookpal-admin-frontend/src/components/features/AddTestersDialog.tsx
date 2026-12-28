import {Autocomplete, Button, Dialog, DialogActions, DialogContent, DialogTitle, TextField} from '@mui/material';
import {useState} from 'react';
import {FeatureTester, User, UsersApi} from '../../api';
import {useCollection} from '../../hooks/useAsyncData';

export const AddTestersDialog = (props: {
  /** Not offered again. */
  testers: FeatureTester[],
  onAdd: (users: User[]) => void,
  onClose: () => void,
}) => {
  const users = useCollection(UsersApi.getAll);
  const [chosen, setChosen] = useState<User[]>([]);
  const offered = users.data.filter((user) => !props.testers.some((tester) => tester.userId === user.userId));

  return (
    <Dialog open onClose={props.onClose} fullWidth maxWidth="sm">
      <DialogTitle>Add people</DialogTitle>
      <DialogContent>
        <Autocomplete
          multiple
          disableCloseOnSelect
          loading={users.loading}
          options={offered}
          value={chosen}
          getOptionLabel={(user) => user.emailAddress}
          getOptionKey={(user) => user.userId}
          onChange={(_event, value) => setChosen(value)}
          renderInput={(params) => (
            <TextField {...params} label="Email address" autoFocus sx={{mt: 1}}
              error={!!users.error} helperText={users.error} />
          )}
        />
      </DialogContent>
      <DialogActions>
        <Button onClick={props.onClose}>Cancel</Button>
        <Button variant="contained" disabled={chosen.length === 0} onClick={() => {
          props.onAdd(chosen);
          props.onClose();
        }}>
          Add
        </Button>
      </DialogActions>
    </Dialog>
  );
};
