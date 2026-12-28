package core;

public class IdleConnections {

    private Node head;
    private Node tail;

    public IdleConnections() {
    }

    public void addConnection(Connection connection){
        Node node = new Node(connection);
        connection.setNode(node);
        connection.updateActivity();
        if(head == null){
            node.setPrevNode(null);
            node.setNextNode(null);
            head = node;
            tail = node;
            return;
        }
        node.setPrevNode(tail);
        tail.setNextNode(node);
        tail = node;
    }

    public void updateConnection(Connection connection){
        Node node = connection.getNode();
        if(node == tail){
            connection.updateActivity();
            return;
        }
        if(head == node){
            head = node.getNextNode();
            if(head != null){
                head.setPrevNode(null);
            }
            addConnection(connection);
            return;
        }
        Node prevNode = node.getPrevNode();
        Node nextNode = node.getNextNode();
        prevNode.setNextNode(nextNode);
        nextNode.setPrevNode(prevNode);
        addConnection(connection);
    }

    public void removeConnection(Connection connection){
        Node node = connection.getNode();
        if(node == tail){
            Node prevNode = node.getPrevNode();
            if(prevNode == null){
                head = null;
                tail = null;
                return;
            }
            tail = prevNode;
            prevNode.setNextNode(null);
            return;
        }
        if(head == node){
            head = node.getNextNode();
            if(head != null){
                head.setPrevNode(null);
            }
            return;
        }
        Node prevNode = node.getPrevNode();
        Node nextNode = node.getNextNode();
        prevNode.setNextNode(nextNode);
        nextNode.setPrevNode(prevNode);
    }

    public Node getHead() {
        return head;
    }

    public Node getTail() {
        return tail;
    }
}
