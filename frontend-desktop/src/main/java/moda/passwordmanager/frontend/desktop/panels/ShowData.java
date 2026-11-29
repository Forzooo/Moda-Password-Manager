package moda.passwordmanager.frontend.desktop.panels;

import moda.passwordmanager.backend.Data;
import moda.passwordmanager.frontend.desktop.Utilities;
import moda.passwordmanager.frontend.desktop.components.*;
import moda.passwordmanager.frontend.desktop.menus.DataPopupMenu;
import moda.passwordmanager.interthreadcommunication.InterThreadCommunication;
import net.miginfocom.swing.MigLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

public class ShowData extends JPanel {

    private final InterThreadCommunication itc;
    private JTabbedPane dataTabbedPane;  // The tabbed pane shows the dataList and the data the user has selected
    private ModernTextField searchBar;

    /**
     * The data shown in the JList, which are updated by the FrontendEventListener
     */
    private final DefaultListModel<Data> userDataModel;
    private final ArrayList<Data> userFilteredData;  // The data that is hidden from the JList when the search bar is used
    private JList<Data> dataList;

    public ShowData(InterThreadCommunication itc){
        super();  // Initialize the Panel

        // Set the attributes given by the JFrame
        this.itc = itc;

        this.userDataModel = new DefaultListModel<>();
        this.userFilteredData = new ArrayList<>();

        initPanel();
        initComponents();
        initListeners();
    }

    /**
     * Set the configuration of the JPanel
     */
    private void initPanel(){
        // A generic boxlayout can be used as it's the only component of the panel
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
    }

    /**
     * Initialize the components of the panel
     */
    private void initComponents(){
        JPanel userDataPanel = new JPanel();  // In the userDataPanel the scrollPane and the search bar are added
        userDataPanel.setLayout(new MigLayout("insets 10 10 10 10, fill"));

        this.dataTabbedPane = new JTabbedPane();

        // Create the JList used to show all the data saved inside the database
        this.dataList = new JList<>();
        this.dataList.setModel(this.userDataModel);
        this.dataList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);  // We allow only one selection to avoid issues
                                                                              // when selecting the Data with Ctrl+Click
        this.dataList.setFont(new Font(UIManager.getString("Moda.GeneralUseFontFamily"), Font.PLAIN, 20));
        this.dataList.setFixedCellHeight(30);
        this.dataList.setBackground(null);

        ModernScrollPane scrollPane = new ModernScrollPane(this.dataList);
        scrollPane.setBorder(new EmptyBorder(10,10,10,10));
        scrollPane.setBackground(Color.WHITE);

        int searchBarSize = 50;  // The size of the search bar
        this.searchBar = new ModernTextField();
        this.searchBar.setMinimumSize(new Dimension(this.searchBar.getWidth(), searchBarSize));

        JLabel searchIconLabel = new JLabel();
        ImageIcon searchIcon = Utilities.getIcon("search_icon.png");
        searchIcon.setImage(searchIcon.getImage().getScaledInstance(searchBarSize, searchBarSize, Image.SCALE_SMOOTH));
        searchIconLabel.setIcon(searchIcon);

        this.searchBar.putClientProperty("JTextField.trailingComponent", searchIconLabel);
        this.searchBar.putClientProperty("JTextField.placeholderText", Utilities.getLocaleString("Moda.ShowData.searchBarPlaceholder"));

        // Add the scroll pane and the search bar into the userDataPanel to make them both in the same tab of the dataTabbedPane
        userDataPanel.add(scrollPane, "grow, push, wrap");
        userDataPanel.add(this.searchBar, "span, growx, pushx");

        this.dataTabbedPane.addTab(getPanelTitle(), userDataPanel);
        add(this.dataTabbedPane);
    }

    /**
     * Initialize all the listeners on the components
     */
    private void initListeners(){
        this.dataList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                super.mouseClicked(e);

                // We ensure that only if an element has been selected we add/selected the Data tab, otherwise a
                // NullPointerException  would be raised
                if (dataList.isSelectionEmpty()){
                    return;
                }

                // We handle a Ctrl+Click to open the tab without selecting it
                if (e.getClickCount() == 1 && e.isControlDown()){
                    // We can retrieve the ID by getting it from the selected data
                    int id = dataList.getSelectedValue().getId();

                    // If the data tab exists we ignore the Ctrl+Click
                    if (!checkDataTabExist(id)){
                        addDataTab(id);  // TODO. Open it asynchronously as the tab won't be open automatically
                    }
                }else if (e.getClickCount() >= 2 && !e.isControlDown()){  // Otherwise, we add/select the data tab only
                                                                          // if Ctrl is not down
                    int id = dataList.getSelectedValue().getId();

                    // If the tab exists, then set it to be the selected one instead of creating a new tab for it
                    if (checkDataTabExist(id)){
                        dataTabbedPane.setSelectedIndex(indexOfDataTab(id));
                    }else{  // Otherwise add the tab
                        addDataTab(id);
                        dataTabbedPane.setSelectedIndex(indexOfDataTab(id));  // Set the tab to be shown to be the one created
                    }
                }
            }

            @Override
            public void mousePressed(MouseEvent e){
                openMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e){
                openMenu(e);
            }

            /**
             * Opens the DataPopupMenu for the specific Data selected
             */
            private void openMenu(MouseEvent e){
                // We have to check whether the MouseEvent is the right one for the Popup Menu, as it differs based on the OS
                if (e.isPopupTrigger()){
                    // We have to manually select the Data the user wants because the Popup Menu does not do it automatically
                    // So we get the point where the click has been made, translate it into an index of the JList and
                    // select it
                    dataList.setSelectedIndex(dataList.locationToIndex(e.getPoint()));

                    // If the user tries to open the menu without selecting a Data, we abort the opening
                    if (dataList.isSelectionEmpty()){
                        return;
                    }

                    DataPopupMenu dataPopupMenu = new DataPopupMenu(itc, dataList.getSelectedValue());
                    dataPopupMenu.show(e.getComponent(), e.getX(), e.getY());  // Show is preferred on setVisibile
                                                                               // as it handles everything
                }
            }
        });

        this.dataList.setCellRenderer(new DefaultListCellRenderer(){
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);

                // As we want to show only the service field we have to set the text of each cell to be it
                Data data = (Data) value;
                setText(data.getService());

                if (isSelected){  // The selected row has black background
                    setBackground(UIManager.getColor("Moda.ShowData.DataList.selectionBackground"));
                } else if (index % 2 == 0) {  // The other rows have two different colors based on the index
                    setBackground(UIManager.getColor("Moda.ShowData.DataList.evenBackground"));
                } else {
                    setBackground(UIManager.getColor("Moda.ShowData.DataList.oddBackground"));
                }

                return this;
            }
        });

        // Adds the mouse wheel button click shortcut to close a tab
        this.dataTabbedPane.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isMiddleMouseButton(e)){
                    int dataTabIndex = dataTabbedPane.indexAtLocation(e.getX(), e.getY());

                    // The index 0 is reserved for the JList tab and cannot be closed. Also, in this way we ignore the
                    // -1 that happens when user clicks in tabbed pane without selecting a tab
                    if (dataTabIndex > 0){
                        dataTabbedPane.remove(dataTabIndex);
                    }
                }
            }
        });

        // Handles the search bar
        this.searchBar.getDocument().addDocumentListener(new DocumentListener(){
            @Override
            public void insertUpdate(DocumentEvent e){
                String searchText = searchBarTextFormatter(searchBar.getText());  // Get the input of the user

                // Iterates over the data shown in the JList and filters, by moving the data into the userFilteredData
                // ArrayList, all the ones that don't match the search bar text
                for (int i = userDataModel.size()-1; i >= 0; i--){
                    Data data = userDataModel.get(i);
                    if (!searchBarTextFormatter(data.getService()).startsWith(searchText)){
                        userFilteredData.add(data);
                        userDataModel.removeElement(data);
                    }
                }
            }

            @Override
            public void removeUpdate(DocumentEvent e){
                String searchText = searchBar.getText().toLowerCase().trim();  // Get the input of the user

                // Iterates over the data filtered and readds it if it now matches the search bar text
                for (int i = userFilteredData.size()-1; i >= 0; i--){
                    Data data = userFilteredData.get(i);
                    if (searchBarTextFormatter(data.getService()).startsWith(searchText)){
                        userDataModel.addElement(data);
                        userFilteredData.remove(data);
                    }
                }
            }

            @Override
            public void changedUpdate(DocumentEvent e){
                // Not relevant to the search
            }
        });
    }

    /**
     * Returns the title of the panel
     */
    public static String getPanelTitle() {
        return Utilities.getLocaleString("Moda.ShowData.panelTitle");
    }

    /**
     * Check whether the service selected, thus its ID, has already a tab
     */
    private boolean checkDataTabExist(int id){
        // TODO. It may occur that the data tab is not found only because thebackend has not sent the results yet, leading
        // TODO. to opening the same tab multiple times
        // Iterate over all the UserData tabs and check if their ID is the same as the one given
        // (We can skip the first one as it is this class)
        for (int i = 1; i < this.dataTabbedPane.getTabCount(); i++){
            Component tab = this.dataTabbedPane.getComponentAt(i);
            if (tab.getClass() == UserData.class && ((UserData) tab).getId() == id){  // Ensure that the tab is a UserData one
                return true;
            }
        }
        return false;
    }

    /**
     * Add a Data object to the JList
     */
    public void addData(Data data){
        int filteredIndex = indexOfId(data.getId(), this.userFilteredData);
        int modelIndex = indexOfId(data.getId(), this.userDataModel);

        // If the tab of the data is open, then we have to update its title and the service field
        int dataTabIndex = indexOfDataTab(data.getId());
        if (dataTabIndex != -1){
            this.dataTabbedPane.setTitleAt(dataTabIndex, data.getService());
            UserData userData = (UserData) this.dataTabbedPane.getComponentAt(dataTabIndex);
            userData.updateServiceFieldText(data.getService());  // We update it because, if the user has renamed the
                                                                 // service with the menu, the service in the tab would
                                                                 // have kept the old text
        }

        // We add the data to the JList directly only if the search bar is not being used or if the new service matches
        // the current filter
        if (this.searchBar.getText().isBlank() ||
                searchBarTextFormatter(data.getService()).startsWith(searchBarTextFormatter(this.searchBar.getText()))){

            // If the previous text of the service was inside the Model (the JList) then we can update it
            if (modelIndex != -1){
                this.userDataModel.setElementAt(data, modelIndex);
            }else if (filteredIndex != -1){  // If the previous text of the service was inside the Filtered List we have
                                             // to remove it from there and add it to the Model instead
                this.userFilteredData.remove(filteredIndex);
                this.userDataModel.addElement(data);
            }else{  // Otherwise the data is new and we can add it to the Model (JList)
                this.userDataModel.addElement(data);
            }
        }else{  // Otherwise we add it to the filtered data and it will be shown when it matches the filter or it becomes
                // blank
            // If the previous text of the service was inside the Model then we have to remove it from there, as otherwise
            // it would still show up in the JList, and add it to the Filtered List
            if (modelIndex != -1){
                this.userDataModel.removeElementAt(modelIndex);
                this.userFilteredData.add(data);
            }else if (filteredIndex != -1){  // If the previous text of the service was inside the Filtered List, then
                                             // we can update it
                this.userFilteredData.set(filteredIndex, data);
            }else{  // Otherwise the data is new and we can add it to the Filtered List
                this.userFilteredData.add(data);
            }
        }
    }

    /**
     * Remove a Data object from the JList
     */
    public void removeData(Data data){
        // We iterate over the model to find the data that has the same ID
        // (We cannot use the contains method as the data given by the FrontendEventListener does not contain the
        // service field)
        for (int i = 0; i < this.userDataModel.size(); i++){
            if (data.getId() == this.userDataModel.get(i).getId()){
                this.userDataModel.removeElementAt(i);
                removeDataTab(data.getId());  // If the data has been deleted from the menu, we have to remove its tab
                return;
            }
        }

        // If it hasn't been found in the model we iterate over the filtered data and remove it
        this.userFilteredData.removeIf(userData -> data.getId() == userData.getId());
        removeDataTab(data.getId());
    }

    /**
     * Add a tab to the TabbedPane with the service selected by the user
     */
    private void addDataTab(int id){
        UserData userDataTab = new UserData(this.itc, id);
        userDataTab.putClientProperty("JTabbedPane.tabClosable", true);  // Set only the tab to be closeable, not the
                                                                         // entire JTabbedPane
        userDataTab.putClientProperty("JTabbedPane.tabCloseCallback",
                (IntConsumer) tabIndex -> this.dataTabbedPane.remove(tabIndex));

        String tabName = userDataTab.getTitle();  // Get the tab name from the object itself
        this.dataTabbedPane.add(tabName, userDataTab);
    }

    /**
     * Remove a tab from the pane based on the ID of the Data, only if it exists
     */
    private void removeDataTab(int id){
        // We have to remove it in this way only if the user deletes the data from the menu as if it's deleted from the
        // UserData the tab is closed automatically
        int dataTabIndex = indexOfDataTab(id);

        if (dataTabIndex != -1){  // We ensure that the data tab exists before removing it
            this.dataTabbedPane.remove(dataTabIndex);
        }
    }

    /**
     * Format a text to match the requirements of the search bar filter: the text must be in lower case and trimmed
     */
    private String searchBarTextFormatter(String text){
        return text.toLowerCase().trim();
    }

    /**
     * Returns the index of the ID inside a Data List. It returns -1 if it does not exist
     */
    private int indexOfId(int id, List<Data> list){
        for (int i = 0; i < list.size(); i++){
            if (id == list.get(i).getId()){
                return i;
            }
        }

        return -1;
    }

    /**
     * Returns the index of the ID inside a Data ListModel. It returns -1 if it does not exist
     */
    private int indexOfId(int id, ListModel<Data> model){
        for (int i = 0; i < model.getSize(); i++){
            if (id == model.getElementAt(i).getId()){
                return i;
            }
        }

        return -1;
    }

    /**
     * Return the index of the UserData tab that has the same ID. -1 is returned if it does not exist
     */
    private int indexOfDataTab(int id){
        // Iterate over all the UserData tabs and check if their ID is the same as the one given
        for (int i = 0; i < this.dataTabbedPane.getTabCount(); i++){
            Component tab = this.dataTabbedPane.getComponentAt(i);
            if (tab.getClass() == UserData.class && ((UserData) tab).getId() == id){  // Ensure that the tab is a UserData one
                return i;
            }
        }
        return -1;
    }
}