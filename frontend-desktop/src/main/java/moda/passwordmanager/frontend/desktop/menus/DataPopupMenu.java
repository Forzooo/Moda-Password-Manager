package moda.passwordmanager.frontend.desktop.menus;

import moda.passwordmanager.backend.Data;
import moda.passwordmanager.frontend.desktop.Application;
import moda.passwordmanager.frontend.desktop.Utilities;
import moda.passwordmanager.interthreadcommunication.Event;
import moda.passwordmanager.interthreadcommunication.InterThreadCommunication;

import javax.swing.*;

/**
 * The DataPopupMenu class provides a popup menu for the ShowData class to allow some operations on the Data displayed
 * in the JList.
 */
public class DataPopupMenu extends JPopupMenu {

    private final InterThreadCommunication itc;
    private final Data data;
    private JMenuItem duplicateItem;
    private JMenuItem deleteItem;
    private JMenuItem renameItem;

    public DataPopupMenu(InterThreadCommunication itc, Data data){
        super();
        this.itc = itc;
        this.data = data;

        initMenuItems();
        initActionListeners();
    }

    /**
     * Initialize all the menu items
     */
    private void initMenuItems(){
        this.duplicateItem = new JMenuItem();
        this.duplicateItem.setText(Utilities.getLocaleString("Moda.DataPopupMenu.duplicateItem"));

        this.deleteItem = new JMenuItem();
        this.deleteItem.setText(Utilities.getLocaleString("Moda.UserData.deleteButton"));

        this.renameItem = new JMenuItem();
        this.renameItem.setText(Utilities.getLocaleString("Moda.DataPopupMenu.renameItem"));

        add(this.duplicateItem);
        add(this.deleteItem);
        add(this.renameItem);
    }

    /**
     * Initialize all the action listeners for the menu items
     */
    private void initActionListeners(){
        // To avoid the need of creating a specific operation for duplicating a Data object, we simply retrieve the Data
        // by its ID and use the "add-data" operation with the same Data object as the DB ignores the ID and always
        // creates a new record
        this.duplicateItem.addActionListener(e -> this.itc.send(new Event("add-data",
                this.itc.request(new Event("get-data", this.data.getId())).getData().getFirst())));
        this.deleteItem.addActionListener(e -> this.itc.send(new Event("delete-data", this.data.getId())));

        // In this case, we could have used the "update-data" operation, however it required substantial changes to the
        // logic. Thus, creating a specific operation was easier to implement
        this.renameItem.addActionListener(e -> {
            // We ask the user the new service name with a JOptionPane
            String newService = JOptionPane.showInputDialog(getRootPane(),
                Utilities.getLocaleString("Moda.DataPopupMenu.renameOptionPane"),
                Application.getApplicationTitle(), JOptionPane.QUESTION_MESSAGE);

            // If the service is null: the user aborted the operation, is blank or is the same we stop the operation
            if (newService == null || newService.isBlank() || data.getService().equals(newService)){
                return;
            }

            itc.send(new Event("rename-data", new Data(data.getId(), newService)));
        });
    }
}
