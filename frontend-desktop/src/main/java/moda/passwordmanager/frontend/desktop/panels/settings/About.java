package moda.passwordmanager.frontend.desktop.panels.settings;

import moda.passwordmanager.frontend.desktop.Utilities;
import moda.passwordmanager.frontend.desktop.panels.Settings;
import moda.passwordmanager.interthreadcommunication.Event;
import moda.passwordmanager.interthreadcommunication.InterThreadCommunication;
import raven.modal.Toast;

import javax.swing.*;

public class About extends Section{

    private JButton checkVersionButton;
    private JCheckBox checkVersionStartupCheckbox;
    private JButton resetDefaultSettingsButton;

    public About(InterThreadCommunication itc){
        super(Utilities.getLocaleString("Moda.About.panelTitle"), itc);
        initComponents();
        initListeners();
        setSelectedSettings();
    }

    /**
     * Initialize the components of the section
     */
    private void initComponents(){
        JLabel authorsLabel = new JLabel();
        authorsLabel.setText(Utilities.getLocaleString("Moda.About.authorsLabel") + ": Forzo, Bronte");

        JLabel licenseLabel = new JLabel();
        licenseLabel.setText(Utilities.getLocaleString("Moda.About.licenseLabel") + ": GPL-3.0 license");

        JPanel versionPanel = new JPanel();

        JLabel versionLabel = new JLabel();
        versionLabel.setText(Utilities.getLocaleString("Moda.About.versionLabel") + ": " + getApplicationVersion());

        this.checkVersionButton = new JButton();
        this.checkVersionButton.setText(Utilities.getLocaleString("Moda.About.checkVersionButton"));

        this.checkVersionStartupCheckbox = new JCheckBox();
        this.checkVersionStartupCheckbox.setText(Utilities.getLocaleString("Moda.About.checkVersionStartupCheckbox"));

        versionPanel.add(versionLabel);
        versionPanel.add(this.checkVersionButton);

        this.resetDefaultSettingsButton = new JButton();
        this.resetDefaultSettingsButton.setText(Utilities.getLocaleString("Moda.About.resetSettingsButton"));

        addOption(authorsLabel);
        addOption(licenseLabel);
        addOption(versionPanel);
        addOption(this.checkVersionStartupCheckbox);
        addOption(this.resetDefaultSettingsButton);
    }

    /**
     * Initialize all the listeners
     */
    private void initListeners(){
        this.checkVersionButton.addActionListener(e -> getItc().send(new Event("check-new-version")));

        this.checkVersionStartupCheckbox.addActionListener(e -> getItc().send(
                new Event("set-check-new-version-on-startup", checkVersionStartupCheckbox.isSelected()))
        );

        this.resetDefaultSettingsButton.addActionListener(e -> resetDefaultSettings());
    }

    /**
     * Get whether the check version on startup is enabled in the settings
     */
    private boolean getCheckVersionStartup(){
        Event getVersion = getItc().request(new Event("is-check-new-version-on-startup"));

        return (boolean) getVersion.getData().getFirst();
    }

    /**
     * Get the application current version from the backend
     */
    private String getApplicationVersion(){
        Event getVersion = getItc().request(new Event("get-application-version"));

        return (String) getVersion.getData().getFirst();
    }

    @Override
    public JPanel getPanel() {
        return this;
    }

    @Override
    protected void setSelectedSettings() {
        // Set the initial status based on the settings file
        this.checkVersionStartupCheckbox.setSelected(getCheckVersionStartup());
    }

    /**
     * Reset the settings to their default values
     */
    private void resetDefaultSettings(){
        getItc().request(new Event("reset-settings"));
        Settings settings = (Settings) getParent();
        settings.reloadSections();
    }
}