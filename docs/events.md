# ITC Events implemented by the Moda Password Manager
Events sections:
* [Default Operations](#default-operations)
* [Data Operations](#data-operations)
* [Database Operations](#database-operations)
* [Google Drive](#google-drive)
* [Utilities](#utilities)

***

## Structure of each Event
* Operation: indicates the name of the Event, used to distinguish each different type of function requested
* Sender: the thread that sends the requests
* Data sent and received: the data that will be sent/received with the operation
* Synchronous: whether it's required to use this Event with the `request` ITC method
* Locked: an operation may be locked until another condition is fulfilled. In that case, the receiver thread will be set
        on sleep until another Thread unlocks the operation.

***

## Default Operations
The default operations are added by the EventListener itself, thus they cannot be added by using the `addOperation`
method.

### Exception Raised
* Operation: `exception-raised`
* Sender: Backend
* Description: Sends to the frontend the exception raised
* Data sent: _String_ the thread name, _Throwable_ the exception raised
* Data received: -
* Synchronous: **not** required

### Close the connection
* Operation: `close-connection`
* Sender: Frontend
* Description: The connection will be closed, thus the execution will be terminated
* Data sent: -
* Data received: -
* Synchronous: **required**

***

## Data Operations
### Set the Master Password
* Operation: `set-master-password`
* Sender: Frontend
* Description: Sends the master password entered by the user
* Data: _char[]_ masterPassword
* Data received: _boolean_ flag that is set to true only if the master password entered is the right one
* Synchronous: **required**
* Locked: **false**

### Update the Master Password
* Operation: `update-master-password`
* Sender: Frontend
* Description: Updates the master password with a new one, reencrypting the tables of the database
* Data sent: _char[]_ new master password
* Data received: -
* Synchronous: **required**
* Locked: **true**, until the master password is set

### Update the service fields
* Operation: `update-service-fields`
* Sender: Backend
* Description: The updated service fields are sent to the Frontend, to be shown in the "Show Data" section
* Data sent: _ArrayList<Data>_ the updated data
* Data received: -
* Synchronous: **not** required
* Locked: **false**

### Get Data
* Operation: `get-data`
* Sender: Frontend
* Description: Request the decrypted data associated with a specific ID
* Data sent: _int_ ID
* Data received: _Data_ decrypted data
* Synchronous: **required**
* Locked: **true**, until the master password is set

### Add Data
* Operation: `add-data`
* Sender: Frontend
* Description: Send the data to the backend to save it inside the database
* Data sent: _Data_ data entered by the user
* Data received: -
* Synchronous: **not** required
* Locked: **true**, until the master password is set

### Delete Data
* Operation: `delete-data`
* Sender: Frontend
* Data sent: _int_ ID
* Data received: -
* Evento di risposta: -
* Synchronous: **not** required
* Locked: **true**, until the master password is set

### Update Data
* Operation: `update-data`
* Sender: Frontend
* Description: Send the updated data to update its record
* Data sent: _Data_ the updated data
* Data received: -
* Synchronous: **required**
* Locked: **true**, until the master password is set

### Rename the data
* Operation: `rename-data`
* Sender: Frontend
* Description: Rename the service field of a data
* Data sent: _Data_ containing only the ID and the updated service field
* Data received: -
* Synchronous: **not** required
* Locked: **true**, until the master password is set

### Decrypt Data
* Operation: `decrypt-data`
* Sender: Frontend
* Description: Decrypt an encrypted _Data_ object
* Data sent: _Data_ the encrypted data
* Data received: _Data_ the decrypted data
* Synchronous: **required**
* Locked: **true**, until the master password is set

***

## Database Operations
### Set the database
* Operation: `set-database`
* Sender: Frontend
* Description: Send the path of the database to use
* Data sent: _String_ path
* Data received: -
* Synchronous: **required**
* Locked: **false**

### Get the database name
* Operation: `get-database-name`
* Sender: Frontend
* Description: Get the name of the database in use
* Data sent: -
* Data received: _String_ name of the database
* Synchronous: **required**
* 

### Get the recent databases
* Operation: `get-recent-databases`
* Sender: Frontend
* Description: Get the paths of the last databases used
* Dati sent: -
* Dati received: _ArrayList<String>_ paths
* Synchronous: **required**
* Locked: **false**

***

## Google Drive
### Get the Google Drive status
* Operation: `get-google-drive`
* Sender: Frontend
* Description: Requests whether Google Drive synchronization is enabled
* Data sent: -
* Data received:  _boolean_ google drive synchronizations status
* Synchronous: **required**
* Locked: **true**, until master password is set

### Set the Google Drive status
* Operation: `set-google-drive`
* Sender: Frontend
* Description: Enable or disable the Google Drive service, which also requires the JSON credentials file used to 
authenticate with Google Drive (only if it has to be enabled)
* Data sent: _boolean_ status of Google Drive, _String_ path of "credentials.json" (only if the status is set to true)
* Data received: -
* Synchronous: **not** required
* Locked: **true**, until master password is set

### Synchronization with Google Drive
* Operation: `google-drive-synchronize`
* Sender: Frontend
* Description: Perform a synchronization with Google Drive
* Data sent: -
* Data received: -
* Synchronous: **not** required
* Locked: **true**, until master password is set

### Google Drive synchronization conflicts
* Operation: `google-drive-synchronization-conflicts`
* Sender: Backend
* Description: During the synchronization some conflicts between the local database and the remote one have been found.
  The user has to solve them by updating the local database with the changes he wants.
* Data sent: _ArrayList<Data>_ the conflict data
* Data received: -
* Synchronous: **not** required
* Locked: **true**, until master password is set

### Google Drive synchronization conflicts solved
* Operation: `google-drive-synchronization-conflicts-solved`
* Sender: Frontend
* Description: The synchronization conflicts found have been solved, thus the local database has been updated, and the
  synchronization can be performed.
* Data sent: -
* Data received: -
* Synchronous: **required**
* Locked: **true**, until master password is set

### Get the Google Drive automatic synchronization
* Operation: `get-google-drive-automatic-synchronization`
* Sender: Frontend
* Description: Request whether the automatic synchronization is enabled
* Data sent: -
* Data received: _boolean_ automatic synchronization status
* Synchronous: **required**
* Locked: **true**, until master password is set

### Set the Google Drive automatic synchronization
* Operation: `set-google-drive-automatic-synchronization`
* Sender: Frontend
* Description: Enable or disable the automatic synchronization
* Data sent: _boolean_ status of the automatic synchronization
* Data received: -
* Synchronous: **not** required
* Locked: **true**, until master password is set

***

## Utilities
### Reset the settings file
* Operation: `reset-settings`
* Sender: Frontend
* Description: Reset the settings file to its default values, while keeping the selected path to the current one
* Data sent: -
* Data received: -
* Synchronous: **required**
* Locked: **false**

### Generate a string
* Operation: `generate-string`
* Sender: Frontend
* Description: Request a randomly generated string, where the parameters of the generation are stored in the settings 
file
* Data sent: -
* Data received: _String_ the generated string
* Synchronous: **required**
* Locked: **false**

### Set the string generation parameters
* Operation: `set-string-generation`
* Sender: Frontend
* Description: Set the parameters of the string generation
* Data sent: _int_ length of the string, _bool_ whether letters are enabled, _bool_ whether numbers are enabled, _bool_ 
whether special characters are enabled
* Data received: -
* Synchronous: **not** required
* Locked: **false**

### Get the string generation parameters
* Operation: `get-generation-configuration`
* Sender: Frontend
* Description: Request the parameters of the string generation
* Data sent: -
* Data received: _int_ length of the string, _bool_ whether letters are enabled, _bool_ whether numbers are enabled, _bool_
  whether special characters are enabled
* Synchronous: **required**
* Locked: **false**

### Get the application theme
* Operation: `get-application-theme`
* Sender: Frontend
* Description: Request the theme used by the application
* Data sent: -
* Data received: _String_ the theme
* Synchronous: **required**
* Locked: **false**

### Set the application theme
* Operation: `set-application-theme`
* Sender: Frontend
* Description: Set the new theme of the application
* Data sent: _String_ the new theme
* Data received: -
* Synchronous: **not** required
* Locked: **false**

### Get the application language
* Operation: `get-application-language`
* Sender: Frontend
* Description: Request the language used by the application
* Data sent: -
* Data received: _String_ language
* Synchronous: **required**
* Locked: **false**

### Set the application theme
* Operation: `set-application-theme`
* Sender: Frontend
* Description: Set the new language of the application
* Data sent: _String_ the new language
* Data received: -
* Synchronous: **not** required
* Locked: **false**

### Get the application version
* Operation: `get-application-version`
* Sender: Frontend
* Description: Request the version of the application
* Data sent: -
* Data received: _String_ the version
* Synchronous: **required**
* Locked: **false**

### Check for a new version
* Operation: `check-new-version`
* Sender: Frontend
* Description: Check for a new version of the application
* Data sent: 
* Data received: _bool_ newVersion, _int_ version (if newVersion is true)
* Synchronous: **not** required
* Locked: **false**

### Is the control for a new version on startup enabled
* Operation: `is-check-new-version-on-startup`
* Sender: Frontend
* Description: Get the control status saved in the settings
* Data sent: -
* Data received: _bool_ status
* Synchronous: **not** required
* Locked: **false**

### Set the control for a new version on startup
* Operation: `set-check-new-version-on-startup`
* Sender: Frontend
* Description: Set the control for a new version on startup
* Data sent: _bool_ status
* Data received: -
* Synchronous: **not** required
* Locked: **false**

### Show a Toast
* Operation: `show-toast`
* Sender: Backend
* Description: The backend tells the Frontend Event Listener to show a Toast containing some data to be displayed to the user
* Data sent: _String_ text of the Toast formatted as the locale string, _String_ the type of the Toast: ERROR, INFO,
             SUCCESS, ... as a String which will be converted to Toast.Type, _Object_ Additional information that is 
             displayed at the end of the locale string (**optional**)
* Data received_ -
* Synchronous: **not** required
* Locked: **false**