package moda.passwordmanager.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.api.client.auth.oauth2.StoredCredential;
import com.google.api.client.json.gson.GsonFactory;
import moda.passwordmanager.backend.googledrive.GoogleDrive;
import moda.passwordmanager.backend.settings.SensitiveSettings;
import moda.passwordmanager.backend.settings.Settings;
import moda.passwordmanager.interthreadcommunication.EventListener;
import moda.passwordmanager.interthreadcommunication.InterThreadCommunication;
import moda.passwordmanager.interthreadcommunication.Event;
import org.apache.commons.io.FileUtils;

import java.io.*;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.LinkedBlockingQueue;

public class Backend extends EventListener {

    private final Cryptography cryptography;
    private final Database database;
    private final GoogleDrive googleDrive;
    private final Settings settings;
    private final SensitiveSettings sensitiveSettings;
    private final Helper helper;

    /**
     * The servicesMap is used to map IDs with the hashCode of the service field
     */
    private HashMap<Integer, Integer> servicesMap;
    private static final int SERVICES_CHUNK = 4;  // The number of services sent per chunk
    private static final String VERSION = "1.0.0";  // The current version of the software

    public Backend(LinkedBlockingQueue<Event> backendQueue, LinkedBlockingQueue<Event> frontendQueue){
        // Set the name of the thread for debug purposes
        super(new InterThreadCommunication(frontendQueue, backendQueue), "Backend");

        migrateDataDirectory();  // Migrate the data directory from a previous version, if it exists
        createDataDirectory();  // Create the folder to store the configuration files inside it

        // Initialize all the backend components
        this.settings = new Settings(Helper.getDataDirectoryPath()+Settings.getFilename());
        this.database = new Database(this.settings.readStringProperty("database/selected"));
        this.cryptography = new Cryptography();
        this.helper = new Helper(this.cryptography);
        this.sensitiveSettings = new SensitiveSettings(this.database, this.helper);
        this.googleDrive = new GoogleDrive(getItc());

        initHandler();  // Initialize all the operations to handle
    }

    /**
     * For Windows only, migrate the Data directory from the previous path to the new one
     */
    private static void migrateDataDirectory(){
        // Other environments haven't been developed when the older path was being used, thus only Windows has to be
        // migrated
        if (Helper.getOS().startsWith("Windows")){
            String oldDataDirectory = System.getenv("AppData") + "\\Moda\\Password-Manager";
            if (Files.exists(Path.of(oldDataDirectory))){  // We migrate it only if it hasn't been done already
                try {
                    FileUtils.moveDirectory(new File(oldDataDirectory), new File(Helper.getDataDirectoryPath()));
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        }
    }

    /**
     * Create the data directory for the software to store inside it its files
     */
    private void createDataDirectory(){
        File dataDirectory = new File(Helper.getDataDirectoryPath());

        // Check whether the directory already exists to avoid recreating it
        if (dataDirectory.exists()){
            return;
        }

        dataDirectory.mkdirs();  // Create the directories
    }

    /**
     * Add all the operations to handle
     */
    private void initHandler(){
        // Set the master password and initialize the service mapping
        addOperation("set-master-password", () -> {
            setMasterPassword((char[]) getRequestData().getFirst());

            // By calling the testMasterPassword method we add the data to the response to let the frontend know whether
            // the master password entered is right or not
            // If it is we call postMasterPasswordInitializationRoutines to execute some methods that required the
            // master password to be set before being called
            if (testMasterPassword()){
                postMaterPasswordInitializationRoutines();
            }
        });

        addLockedOperation("update-master-password", () -> {
            updateMasterPassword();
            showToast("Moda.Toast.updateMasterPassword", "SUCCESS");
        });

        // Save the data and update the service fields
        addLockedOperation("add-data", () -> {
            // Encrypt the data with the helper, then add it
            this.database.addDataRecord(this.helper.encryptData((Data) getRequestData().getFirst()));
            this.helper.executeInBackground(this::updateServiceFields);
            showToast("Moda.Toast.addDataSuccessful", "SUCCESS");
        });

        addLockedOperation("get-data", this::getData);

        // Delete a record from the database and update the service fields
        addLockedOperation("delete-data", () -> {
            this.database.deleteDataRecord((int) getRequestData().getFirst());
            this.helper.executeInBackground(this::updateServiceFields);
            showToast("Moda.Toast.deletedDataSuccessful", "SUCCESS");
        });

        // Change a data and update the service fields
        addLockedOperation("update-data", () -> {
            // Encrypt the data with the helper before saving it
            this.database.updateDataRecord(this.helper.encryptData((Data) getRequestData().getFirst()));
            this.helper.executeInBackground(this::updateServiceFields);
        });

        addLockedOperation("rename-data", () -> {
            Data data = (Data) getRequestData().getFirst();
            Data encryptedData = new Data(data.getId(), this.helper.encrypt(data.getService()));
            this.database.renameDataServiceField(encryptedData);
            this.helper.executeInBackground(this::updateServiceFields);
        });

        addLockedOperation("decrypt-data", () -> addResponseData(this.helper.decryptData((Data) getRequestData().getFirst())));

        addOperation("generate-string", this::generateString);
        addOperation("set-string-generation", () -> {
            setStringGeneration();
            showToast("Moda.Toast.stringGeneration", "SUCCESS");
        });
        addOperation("get-string-generation", this::getStringGeneration);

        // Set a database path and reset the service fields
        addOperation("set-database", () -> {
            String path = (String) getRequestData().getFirst();
            setDatabasePath(path);
            updateRecentDatabases(path);  // Update the recent databases list with this path

            // As a new database is set, we would need to reset the service fields to update the Frontend with the new
            // data but, due to the new configuration of the Application, when don't have to anymore: the database now can
            // only be set in the Startup dialog which is before the initServiceMapping is called
        });

        addOperation("get-database-name", () -> addResponseData(this.database.getName()));

        addOperation("reset-settings", () -> {
            // After resetting the settings file, we have to set again the database selected property to the current
            // database in use
            this.settings.reset();
            this.settings.writeSubproperty("database/selected", this.database.getPath());
            showToast("Moda.Toast.resetSettings", "SUCCESS");
        });

        addLockedOperation("get-google-drive", () ->
                addResponseData(this.sensitiveSettings.readBooleanProperty("google_drive/enabled")));
        addLockedOperation("set-google-drive", () -> {
            // If the first data is set to true, then the user wants to enable Google Drive
            if (Boolean.parseBoolean(getRequestData().getFirst().toString())){
                authenticateGoogleDrive();
            }else{
                unauthenticateGoogleDrive();
            }
        });

        // Synchronize with Google Drive and update the service fields
        addLockedOperation("google-drive-synchronize", () -> {
            synchronizeGoogleDrive();
            this.helper.executeInBackground(this::updateServiceFields);
        });

        addLockedOperation("google-drive-synchronization-conflicts-solved", () -> {
            this.googleDrive.setConflictsSolved();
            showToast("Moda.Toast.solvedGoogleDriveConflicts", "SUCCESS");
            synchronizeGoogleDrive();  // After the conflicts are solved, we can resynchronize
        });

        addLockedOperation("get-google-drive-automatic-synchronization", () ->
                addResponseData(this.sensitiveSettings.readBooleanProperty("google_drive/automatic_synchronization"))
        );

        addLockedOperation("set-google-drive-automatic-synchronization", () ->
                this.sensitiveSettings.writeProperty("google_drive/automatic_synchronization", getRequestData().getFirst()));

        addOperation("get-recent-databases", () -> addResponseData(this.settings.readListProperty("database/recent")));

        addOperation("get-application-theme", () -> addResponseData(this.settings.readStringProperty("appearance/theme")));
        addOperation("set-application-theme", () -> this.settings.writeSubproperty("appearance/theme", getRequestData().getFirst()));

        addOperation("get-application-language", () -> addResponseData(this.settings.readStringProperty("appearance/language")));
        addOperation("set-application-language", () -> this.settings.writeSubproperty("appearance/language", getRequestData().getFirst()));

        addOperation("get-application-version", () -> addResponseData(Backend.VERSION));
        addOperation("check-new-version", this::checkNewVersion);
        addOperation("is-check-new-version-on-startup", () -> addResponseData(
                this.settings.readBooleanProperty("check_version_on_startup")));
        addOperation("set-check-new-version-on-startup", () ->
                this.settings.writeProperty("check_version_on_startup", getRequestData().getFirst()));
    }

    /**
     * Provide the method used for uncaught exceptions. It must be public otherwise the thread object
     * that is inside the main method, cannot access it
     */
    public void handleException(Thread t, Throwable e) {
        // Create the traceback file that contains the full stack trace of the exception before anything else
        createTracebackFile(t,e);
        this.database.closeConnection();  // Close the connection with the database

        // Before sending the exception we need to send back the event because if the request one is a synchronous
        // one, then EDT is waiting for the response before handling the exception
        handleExceptionRaised();

        // Send the event to the frontend with the exception communication
        Event event = new Event("exception-raised");
        event.addData(t.getName());
        event.addData(e);

        // Receive the response from the frontend
        Event frontendResponse = getItc().request(event);

        // Check whether the event response is close-connection to stop the execution
        if (frontendResponse.getOperation().equals("close-connection")){
            event = new Event("close-connection");  // Create the event to confirm the stop
            getItc().send(event);  // Send the event
        }
    }

    /**
     * Create a traceback file containing the full stack trace exception
     */
    private void createTracebackFile(Thread thread, Throwable throwable){
        // StringWriter and PrintWriter are used to get the stack trace of the exception into the string format
        StringWriter stringWriter = new StringWriter();
        PrintWriter printWriter = new PrintWriter(stringWriter);
        throwable.printStackTrace(printWriter);

        try {
            File traceback = new File(Helper.getDataDirectoryPath()+"traceback-"+
                    LocalDateTime.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("uuuu-MM-dd-HH-mm-ss")) +".txt");
            traceback.createNewFile();  // Create the traceback file

            // Write the stack inside the traceback file
            FileWriter fileWriter = new FileWriter(traceback);
            fileWriter.write("The following exception occurred in the " + thread.getName() + " thread\r\n"+
                    stringWriter);
            fileWriter.close();

        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Set the master password of the cryptography object
     * @param masterPassword The master password provided by the user
     */
    private void setMasterPassword(char[] masterPassword){
        // We avoid converting the char array to a String, otherwise it would remain in memory until GBC clears it
        this.cryptography.setMasterPassword(Helper.charToBytes(masterPassword));
    }

    /**
     * Test the master password the user has entered at the login to know whether is wrong
     * @return Returns a boolean value to locally indicate whether the master password is right
     */
    private boolean testMasterPassword(){
        // Get the first sensitive setting to try to decrypt it
        // Note that we cannot use a record from the Data table as they may not have been added yet, even though
        // the sensitive settings already exist with a defined master password
        String testSetting = this.database.getFirstSensitiveSettingRecord();

        // If the setting is null, it means the sensitive settings table hasn't been created yet, thus the master password
        // is always correct
        if (testSetting == null){
            addResponseData(true);
            return true;
        }

        // Try to decrypt it and add the data to the event based on whether an exception has been thrown
        try{
            this.helper.decrypt(testSetting);
            addResponseData(true);
            return true;
        } catch (RuntimeException e){
            addResponseData(false);
            return false;
        }
    }

    /**
     * Executes in background all the initialization methods that required the master password to be set
     */
    private void postMaterPasswordInitializationRoutines(){
        this.helper.executeInBackground(() -> {
            this.sensitiveSettings.init();

            // After the sensitive settings are initialized we can unlock all the Google Drive operations that depend on it
            // them
            unlockOperation("get-google-drive");
            unlockOperation("set-google-drive");
            unlockOperation("google-drive-synchronize");
            unlockOperation("google-drive-synchronization-conflicts-solved");
            unlockOperation("get-google-drive-automatic-synchronization");
            unlockOperation("set-google-drive-automatic-synchronization");
        });

        // After the master password has been set we can unlock all the operations that depend on it
        this.helper.executeInBackground(() -> {
            unlockOperation("add-data");
            unlockOperation("get-data");
            unlockOperation("delete-data");
            unlockOperation("update-data");
            unlockOperation("rename-data");
            unlockOperation("decrypt-data");
            unlockOperation("update-master-password");
        });

        this.helper.executeInBackground(3, this::initServiceMapping);
        this.helper.executeInBackground(this::startGoogleDrive);  // Initialize the connection with Google Drive
                                                                  // only if enabled by the user

        // We delay it by 30 seconds to allow the frontend to be initialized correctly, otherwise
        // if it is sent without waiting it can lead to a deadlock on the frontend thread as it's waiting for
        // responses by the backend
        this.helper.executeInBackground(30, () -> {
            // If the version control on startup is enabled then we check it in the background and send the result
            // to the FrontendEventListener
            if (this.settings.readBooleanProperty("check_version_on_startup")){
                checkNewVersion();
            }
        });
    }

    /**
     * Initialize the mapping of the service fields and send them in chunks
     */
    private void initServiceMapping(){
        this.servicesMap = new HashMap<>();  // Initialize the HashMap to associate IDs with their hash

        // Initialize an ArrayList that stores the data objects that are sent to the Frontend
        ArrayList<Data> dataToSend = new ArrayList<>();
        List<Data> serviceFields = this.database.getDataServiceFields();

        for (int i = 0; i < serviceFields.size(); i++){
            // Check the current size of the data to send to know if a chunk size is reached to send it
            if (dataToSend.size() >= SERVICES_CHUNK){
                Event updateService = new Event("update-service-fields", dataToSend);
                getItc().send(updateService);

                // We need to recreate the dataToSend object as otherwise it would use the same address as the one sent
                // to the FrontendEventListener which would raise a concurrent exception
                dataToSend = new ArrayList<>();
            }

            Data data = serviceFields.get(i);

            // Add the ID and the hash of the service to the map
            this.servicesMap.put(data.getId(), data.getService().hashCode());

            // Create a Data object with the ID and the decrypted service string
            dataToSend.add(new Data(data.getId(), this.helper.decrypt(data.getService())));
        }

        // Create the Event with the data and send it only if the data is not empty
        if (!dataToSend.isEmpty()){
            Event updateService = new Event("update-service-fields", dataToSend);
            getItc().send(updateService);
        }
    }

    /**
     * Retrieve all the service fields with their IDs from the database, compare their hashes and decrypt the updated
     * ones to send them to the frontend
     */
    private void updateServiceFields(){
        List<Data> serviceFields = this.database.getDataServiceFields();  // Read the service fields from the DB
        ArrayList<Data> updatedData = new ArrayList<>();  // The data to send to the frontend is stored here

        // It's required to initialize an ArrayList over the KeySet because otherwise we would have that updating
        // the keyset, with the removal of IDs, would also update the servicesMap
        // The ID are stored to remove all the ones that are inside the database, thus if the ArrayList is not empty,
        // that means at least one ID has been deleted from the DB
        ArrayList<Integer> servicesMapID = new ArrayList<>(this.servicesMap.keySet());

        // Iterate over the Data of the Database
        for (int i = 0; i < serviceFields.size(); i++){
            // Check the current size of the data to send to know if a chunk size is reached to send it
            if (updatedData.size() >= SERVICES_CHUNK){
                Event updateService = new Event("update-service-fields", updatedData);
                getItc().send(updateService);

                // We need to recreate the dataToSend object as otherwise it would use the same address as the one sent
                // to the FrontendEventListener which would raise a concurrent exception
                updatedData = new ArrayList<>();
            }

            Data data = serviceFields.get(i);

            int id = data.getId();
            int hash = data.getService().hashCode();

            // Check if the ID already exists or is a new one
            if (this.servicesMap.containsKey(id)){
                // If the hashes of the service are different, then it means the service field has been updated
                if (this.servicesMap.get(id) != hash){
                    updatedData.add(new Data(id, this.helper.decrypt(data.getService())));
                    this.servicesMap.replace(id, hash);
                }
                servicesMapID.remove((Integer) id);  // Remove the ID from the list because it has been found
            }else{  // Because the ID is new we can add it to the servicesMap and add it to the data to send
                this.servicesMap.put(id, hash);
                updatedData.add(new Data(id, this.helper.decrypt(data.getService())));
            }
        }

        // Iterate over the IDs that haven't been deleted, and set their service field to be empty to remove them
        // from the frontend
        for (Integer id : servicesMapID){
            // Check the current size of the data to send to know if a chunk size is reached to send it
            if (updatedData.size() >= SERVICES_CHUNK){
                Event updateService = new Event("update-service-fields", updatedData);
                getItc().send(updateService);

                // We need to recreate the dataToSend object as otherwise it would use the same address as the one sent
                // to the FrontendEventListener which would raise a concurrent exception
                updatedData = new ArrayList<>();
            }

            updatedData.add(new Data(id, ""));
            this.servicesMap.remove(id);  // Remove the ID from the service map as it has been deleted
        }

        // Create the Event with the data and send it only if the data is not empty
        if (!updatedData.isEmpty()){
            Event updateService = new Event("update-service-fields", updatedData);
            getItc().send(updateService);
        }
    }

    /**
     * Send to the Frontend Event Listener a message that has to be displayed in a Toast
     */
    private void showToast(String localeString, String type){
        Event showToast = new Event("show-toast", localeString);
        showToast.addData(type);

        getItc().send(showToast);
    }

    /**
     * Send to the Frontend Event Listener a message that has to be displayed in a Toast
     */
    private void showToast(String localeString, String type, Object additional){
        Event showToast = new Event("show-toast", localeString);
        showToast.addData(type);
        showToast.addData(additional);

        getItc().send(showToast);
    }

    /**
     * Retrieve the data with the associated id from the database and decrypt it
     */
    private void getData() {
        int id = (int) getRequestData().getFirst();  // The ID of the record to read
        Data singleData = this.database.getDataRecord(id);  // Retrive the data associated with the ID

        addResponseData(this.helper.decryptData(singleData));  // Decrypt the data with the helper
    }

    /**
     * Randomly generate a string of a certain length
     */
    private void generateString(){
        // Retrieve the properties from the settings
        int stringLength = this.settings.readIntProperty("string_generation/length");

        // (This is an additional server-side check to the frontend one in the case the user has modified the settings file
        // without using the application)
        // If the string length has been set to less than 1, then we avoid an exception by sending an empty string
        if (stringLength < 1){
            addResponseData("");
            return;
        }

        boolean letters = this.settings.readBooleanProperty("string_generation/letters");
        boolean numbers = this.settings.readBooleanProperty("string_generation/numbers");
        boolean special = this.settings.readBooleanProperty("string_generation/special");

        char[] stringCharacters = generateStringCharacters(letters, numbers, special);  // Generate the characters

        // (This is an additional server-side check to the frontend one)
        // If not at least one of the configuration parameters has been selected, then we send an empty string to avoid
        // an exception that arises in the generateRandomString method
        if (stringCharacters.length == 0){
            addResponseData("");
            return;
        }

        addResponseData(Helper.generateRandomString(stringLength, stringCharacters).toString());
    }

    /**
     * Generate the string characters used for the string generation
     * @param letters Flag to indicate whether letters are generated
     * @param numbers Flag to indicate whether numbers are generated
     * @param special Flag to indicate whether special characters are generated
     * @return A char array that contains all the characters chosen for the string generation
     */
    private char[] generateStringCharacters(boolean letters, boolean numbers, boolean special){
        // Initialize the arrays with the different options of the characters
        char[] lettersArray = {
                'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J', 'K', 'L', 'M',
                'N', 'O', 'P', 'Q', 'R', 'S', 'T', 'U', 'V', 'W', 'X', 'Y', 'Z',
                'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i', 'j', 'k', 'l', 'm',
                'n', 'o', 'p', 'q', 'r', 's', 't', 'u', 'v', 'w', 'x', 'y', 'z'
        };

        char[] numbersArray = {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9'};

        char[] specialArray = {
                '!', '?', '.', ',', '#', '$', '%', '&', '\'', '"', '(', ')', '+',
                '-', '*', ':', ';', '@', '^', '_', '[', ']', '{', '}', '<', '>'
        };

        // Define the set as an ArrayList as it's easier to handle
        ArrayList<Character> stringCharactersArrayList = new ArrayList<>();

        if (letters){
            for (char letter : lettersArray){
                stringCharactersArrayList.add(letter);
            }
        }

        if (numbers){
            for (char number : numbersArray){
                stringCharactersArrayList.add(number);
            }
        }

        if (special){
            for (char specialCharacter : specialArray){
                stringCharactersArrayList.add(specialCharacter);
            }
        }

        // Convert the ArrayList to a char array for compatibility with string generation
        char[] stringCharacters = new char[stringCharactersArrayList.size()];

        for (int i = 0; i < stringCharacters.length; i++){
            stringCharacters[i] = stringCharactersArrayList.get(i);
        }

        return stringCharacters;
    }

    /**
     * Set in the settings file the user preferences for the generation of strings
     */
    private void setStringGeneration(){
        List<Object> requestData = getRequestData();

        int length = (int) requestData.getFirst();  // The length of the string
        boolean letters = (boolean) requestData.get(1);  // Flag to indicate whether letters are generated
        boolean numbers = (boolean) requestData.get(2);  // Flag to indicate whether numbers are generated
        boolean special = (boolean) requestData.get(3);  // Flag to indicate whether special characters are generated

        this.settings.writeSubproperty("string_generation/length", length);
        this.settings.writeSubproperty("string_generation/letters", letters);
        this.settings.writeSubproperty("string_generation/numbers", numbers);
        this.settings.writeSubproperty("string_generation/special", special);
    }

    /**
     * Set the database to use and save the path into the settings
     * @param databasePath The path of the database chosen
     */
    private void setDatabasePath(String databasePath){
        this.settings.writeSubproperty("database/selected", databasePath);  // Set the path of the database
        this.database.change(databasePath);  // Set the new database to be the one used
    }

    /**
     * Retrieve from the settings file all the parameters of the string generation
     */
    private void getStringGeneration(){
        // Retrieve the properties from the settings
        addResponseData(this.settings.readIntProperty("string_generation/length"));
        addResponseData(this.settings.readBooleanProperty("string_generation/letters"));
        addResponseData(this.settings.readBooleanProperty("string_generation/numbers"));
        addResponseData(this.settings.readBooleanProperty("string_generation/special"));
    }

    /**
     * Change the current master password in use for the database, and encrypt the data with the new password
     */
    private void updateMasterPassword(){
        ArrayList<Data> newDataRecords = new ArrayList<>();

        // Get all the data from the database, decrypt it and add it to newData to let them be re-encrypted with the
        // new master password
        for (Data data : this.database.getDataRecords()){
            newDataRecords.add(this.helper.decryptData(data));
        }

        // Decrypt all the sensitive settings and add it to the new HashMap to let them be re-encrypted
        Map<String, String> sensitiveSettingsRecords = this.database.getSensitiveSettingsRecords();
        sensitiveSettingsRecords.replaceAll((k, v) -> this.helper.decrypt(v));

        setMasterPassword((char[]) getRequestData().getFirst());  // Set the new master password before re-encrypting the data

        // Iterate over the decrypted data and encrypt them again
        newDataRecords.replaceAll(this.helper::encryptData);
        sensitiveSettingsRecords.replaceAll((k, v) -> this.helper.encrypt(v));

        // Update all the records of the database with the new ones
        this.database.updateDataRecords(newDataRecords);
        this.database.updateSensitiveSettingsRecords(sensitiveSettingsRecords);
    }

    /**
     * Start the Google Drive communication and the automatic synchronization only if they're enabled in the Sensitive
     * Settings
     */
    private void startGoogleDrive(){
        if (this.sensitiveSettings.readBooleanProperty("google_drive/enabled")){
            this.googleDrive.init(this.sensitiveSettings.readStringProperty("google_drive/credentials"),
                    this.sensitiveSettings.readStringProperty("google_drive/stored_credentials"));
        }

        // We need to schedule the synchronization even if the Google Drive module is not enabled because otherwise
        // it can happen that the synchronization is scheduled more than one time
        this.helper.executePeriodicallyInBackground(this::automaticSynchronizeGoogleDrive, 60);
    }

    /**
     * Enable in the Sensitive Settings the Google Drive synchronization and move the user credentials.json into the local
     * appdata folder, then authenticate the user
     */
    private void authenticateGoogleDrive(){
        String credentialsPath = (String) getRequestData().get(1);  // The path of the credentials.json file
        String credentials;  // The entire file is read and stored inside a String, then it is saved in the database encrypted
        try {
            credentials = Files.readString(Path.of(credentialsPath));  // The file must be read using this method instead
                                                     // of FileReader readAllAsString to keep compatibility with JDK 21
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        this.sensitiveSettings.writeProperty("google_drive/credentials", credentials);

        // Start the Google Drive communication where the stored credentials are null as they are not defined yet
        StoredCredential storedCredentials = this.googleDrive.init(credentials, null);
        try {
            Files.delete(Path.of(credentialsPath));  // Delete the file to avoid leaving the keys in plaintext
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        // To allow the credentials to be parsed to JSON, as the GoogleDrive.authentication method requires, they first
        // need to be converted to a Map object, otherwise it cannot be parsed
        Map<String, Object> storedCredentialsMap = new HashMap<>();
        storedCredentialsMap.put("accessToken", storedCredentials.getAccessToken());
        storedCredentialsMap.put("refreshToken", storedCredentials.getRefreshToken());
        storedCredentialsMap.put("expirationTimeMilliseconds", storedCredentials.getExpirationTimeMilliseconds());


        this.sensitiveSettings.writeProperty("google_drive/enabled", true);  // Set Google Drive to enabled
        try {
            this.sensitiveSettings.writeProperty("google_drive/stored_credentials",
                    new GsonFactory().toString(storedCredentialsMap));  // The Map has to be parsed using a Gson factory
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Disable in the Sensitive Settings the Google Drive synchronization and delete the stored credentials
     */
    private void unauthenticateGoogleDrive(){
        this.sensitiveSettings.writeProperty("google_drive/enabled", false);
        this.sensitiveSettings.writeProperty("google_drive/credentials", "");
        this.sensitiveSettings.writeProperty("google_drive/stored_credentials", "");
    }

    /**
     * Synchronize the database with Google Drive and add the result of the operation
     */
    private void synchronizeGoogleDrive(){
        // Based on the result of the synchronization we send a different Toast to the Frontend Event Listener
        if (this.googleDrive.sync(this.database.getPath(), this.database.getName())){
            showToast("Moda.Toast.googleDriveSynchronizationSuccessful", "SUCCESS");
        }else{
            showToast("Moda.Toast.googleDriveSynchronizationUnsuccessful", "ERROR");
        }
    }

    /**
     * Synchronization performed automatically every 60 seconds
     */
    private void automaticSynchronizeGoogleDrive(){
        // Ensure that Google Drive is enabled, and the automatic synchronization is enabled before synchronizing
        if (this.sensitiveSettings.readBooleanProperty("google_drive/enabled") &&
                this.sensitiveSettings.readBooleanProperty("google_drive/automatic_synchronization")){
            synchronizeGoogleDrive();
            this.helper.executeInBackground(this::updateServiceFields);  // Update the service fields in the Frontend
        }
    }

    /**
     * Add to the recent databases the one with the path provided, otherwise if it already exists set it to be first
     */
    private void updateRecentDatabases(String path){
        List<Object> recentDatabases = this.settings.readListProperty("database/recent");
        int pathIndex = recentDatabases.indexOf(path);  // Get the index of the path from the list

        // If the index of the path is not -1, it means that the path has already been added to the list
        if (pathIndex != -1){
            recentDatabases.remove(pathIndex);
        }
        recentDatabases.addFirst(path);  // Add the path as the first element of the list
        this.settings.writeListSubproperty("database/recent", recentDatabases);  // Write the updated list in the settings
    }

    /**
     * Get the latest version released of the application using the GitHub API.
     * @return Returns the latest version, or an empty string if an exception occurred.
     */
    private String getLatestReleasedVersion(){
        HttpClient httpClient = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest
                .newBuilder(URI.create("https://api.github.com/repos/forzooo/Moda-Password-Manager/releases"))
                .GET()
                .setHeader("Content-Type", "application/json")
                .build();

        try {
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

            // Instantiate an object mapper to parse the JSON and retrieve the latest version
            ObjectMapper objectMapper = new ObjectMapper();
            JsonNode content = objectMapper.readTree(response.body());

            httpClient.close();  // The client can be closed after the body of the response is read

            return content.get(0).get("tag_name").asText();
        } catch (ConnectException e) {
            httpClient.close();
            showToast("Moda.Toast.checkNewVersionNetworkException", "ERROR");
            return "";
        } catch (IOException | InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Check for a new version of the software and send a Toast based on the result
     */
    private void checkNewVersion(){
        String latestVersion = getLatestReleasedVersion();  // Retrieve the latest version from the GitHub repository

        // If an exception occurred, we abort the operation
        if (latestVersion.isBlank()){
            return;
        }

        // The user already has the latest version
        if (latestVersion.equals(Backend.VERSION)){
            showToast("Moda.Toast.checkNewVersionLatest", "INFO");
        }else{  // If the version is not the latest we send the new version number too
            showToast("Moda.Toast.checkNewVersionAvailable", "INFO", latestVersion);
        }
    }
}
