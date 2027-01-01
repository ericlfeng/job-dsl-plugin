package javaposse.jobdsl.plugin

import com.cloudbees.hudson.plugins.folder.AbstractFolderProperty
import com.cloudbees.hudson.plugins.folder.Folder
import hudson.model.AllView
import hudson.model.Items
import javaposse.jobdsl.dsl.Item

class DslItemConfigurer {
    private static final String XML_HEADER = "<?xml version='1.1' encoding='UTF-8'?>"
    private static final String CURRENT_VIEWS = 'currentViews'

    /**
     * Merge an {@link AbstractFolderProperty} into a new {@link Item}'s properties.
     *
     * @param item the property to merge
     * @param dslItem the DSL item to merge the properties into
     */
    static void mergeCredentials(AbstractFolderProperty<?> property, Item dslItem) {
        String xml = Items.XSTREAM2.toXML(property)
        Node node = new XmlParser().parseText(XML_HEADER + xml)
        dslItem.configure { p -> p / 'properties' << node }
    }

    /**
     * Get the XML of an {@link Item} with the config files of a folder, unless the item defines config files.
     *
     * The files are inserted as Jenkins writes them. Parsing and printing them like the credentials would convert
     * Windows line ends and empty the files that contain only white space.
     *
     * @param property the property that holds the config files of the folder
     * @param dslItem the DSL item to merge the config files into
     * @return the XML of the item
     */
    static String mergeConfigFiles(AbstractFolderProperty<?> property, Item dslItem) {
        String name = property.class.name
        boolean defined = false
        dslItem.configure { p ->
            Node properties = p / 'properties'
            defined = properties.children().any { it instanceof Node && it.name() == name }
            if (!defined) {
                properties.appendNode(name)
            }
        }

        String xml = dslItem.xml
        defined ? xml : xml.replace("<$name></$name>", Items.XSTREAM2.toXML(property))
    }

    /**
     * Leave out the views of an {@link Item}, unless it defines views. {@link #insertViews} adds the current views of
     * the folder in their place.
     *
     * @param folder the folder that is going to be updated
     * @param dslItem the DSL item to leave out the views of
     */
    static void omitDefaultViews(Folder folder, Item dslItem) {
        dslItem.configure { p ->
            Node folderViews = p / 'folderViews'
            Node views = folderViews / 'views'
            // The template contains the default view, so its presence doesn't mean that the item defines views.
            if (views.children().every { isDefaultView(it) }) {
                folderViews.remove(views)
                folderViews.appendNode(CURRENT_VIEWS)

                String currentPrimaryView = folder.folderViews.primaryView
                Node primaryView = folderViews / 'primaryView'
                if (currentPrimaryView && primaryView.text() in ['', AllView.DEFAULT_VIEW_NAME]) {
                    primaryView.value = currentPrimaryView
                }
            }
        }
    }

    /**
     * Get the XML of an {@link Item} with the current views of a folder, if {@link #omitDefaultViews} left them out.
     *
     * The views are copied from the XML of the folder, because they refer to the folder by a relative path.
     *
     * @param folder the folder that is going to be updated
     * @param xml the XML of the DSL item
     * @return the XML of the DSL item with the views of the folder
     */
    static String insertViews(Folder folder, String xml) {
        String current = Items.XSTREAM2.toXML(folder)
        int start = current.indexOf('<views>', current.indexOf('<folderViews'))
        int end = current.lastIndexOf('</views>', current.lastIndexOf('</folderViews>')) + '</views>'.length()
        xml.replace("<$CURRENT_VIEWS></$CURRENT_VIEWS>", current[start..<end])
    }

    private static boolean isDefaultView(Node view) {
        view.name() == AllView.name && view.name.text() == AllView.DEFAULT_VIEW_NAME
    }
}
